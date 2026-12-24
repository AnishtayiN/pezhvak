package ava.music.util

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import ava.music.data.Song
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Real waveform peaks for the SoundCloud-style seek bar and the ringtone
 * trimmer. Decoded once per song in the background, cached as tiny binary
 * files; a deterministic smoothed fallback covers undecodable files.
 */
object WaveformCache {

    const val SEEK_BARS = 140
    const val TRIM_BARS = 700

    private fun dir(context: Context) = File(context.filesDir, "waveform").apply { mkdirs() }
    private fun file(context: Context, songId: Long, bars: Int) = File(dir(context), "w_${songId}_$bars.bin")

    fun load(context: Context, songId: Long, bars: Int = SEEK_BARS): FloatArray? = runCatching {
        val f = file(context, songId, bars)
        if (!f.exists() || f.length() != bars * 4L) return null
        val bytes = f.readBytes()
        val buf = java.nio.ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        FloatArray(bars) { buf.float }
    }.getOrNull()

    fun save(context: Context, songId: Long, peaks: FloatArray) {
        runCatching {
            val buf = java.nio.ByteBuffer.allocate(peaks.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            peaks.forEach { buf.putFloat(it) }
            file(context, songId, peaks.size).writeBytes(buf.array())
        }
    }

    /** Deterministic, natural-looking fallback (seeded by song id). Pure. */
    fun fallback(songId: Long, bars: Int = SEEK_BARS): FloatArray {
        var seed = songId * 2654435761L + 12345
        fun rnd(): Float {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            return ((seed ushr 33) and 0xFFFF).toFloat() / 65535f
        }
        val raw = FloatArray(bars) { 0.25f + 0.75f * rnd() }
        // smooth + musical envelope so it reads like a real track
        return FloatArray(bars) { i ->
            val t = i.toFloat() / bars
            val env = 0.55f + 0.45f * sin(t * Math.PI).toFloat()
            val s = (raw[maxOf(0, i - 1)] + raw[i] * 2f + raw[minOf(bars - 1, i + 1)]) / 4f
            (s * env).coerceIn(0.06f, 1f)
        }
    }

    /**
     * Decode the song (mono-mixed absolute peaks per bucket). Cancellable,
     * IO-bound; returns null on failure/cancellation. Never throws.
     */
    suspend fun compute(context: Context, song: Song, bars: Int = SEEK_BARS): FloatArray? =
        withContext(Dispatchers.IO) {
            load(context, song.id, bars)?.let { return@withContext it }
            val peaks = runCatching {
                val extractor = MediaExtractor()
                var decoder: MediaCodec? = null
                try {
                    extractor.setDataSource(context, song.contentUri, null)
                    var track = -1
                    for (i in 0 until extractor.trackCount) {
                        val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                        if (mime.startsWith("audio/")) { track = i; break }
                    }
                    if (track < 0) return@runCatching null
                    extractor.selectTrack(track)
                    val format = extractor.getTrackFormat(track)
                    val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    val durationUs = format.getLong(MediaFormat.KEY_DURATION)
                    if (durationUs <= 0 || sampleRate <= 0) return@runCatching null
                    decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
                    if (Build.VERSION.SDK_INT >= 24) {
                        runCatching { format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) }
                    }
                    decoder.configure(format, null, null, 0)
                    decoder.start()

                    val sums = FloatArray(bars)
                    val counts = LongArray(bars)
                    var maxPeak = 0f
                    var inputDone = false
                    val info = MediaCodec.BufferInfo()
                    var lastPosUs = 0L
                    while (coroutineContext.isActive) {
                        if (!inputDone) {
                            val idx = decoder.dequeueInputBuffer(1000)
                            if (idx >= 0) {
                                val size = extractor.readSampleData(decoder.getInputBuffer(idx)!!, 0)
                                if (size < 0) {
                                    decoder.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    decoder.queueInputBuffer(idx, 0, size, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outIdx = decoder.dequeueOutputBuffer(info, 1000)
                        if (outIdx >= 0) {
                            if (info.size > 0) {
                                val pcm = decoder.getOutputBuffer(outIdx)!!.order(ByteOrder.LITTLE_ENDIAN)
                                pcm.position(info.offset)
                                val samples = info.size / 2
                                val frames = samples / channels
                                val bucketBase = lastPosUs.toDouble() / durationUs * bars
                                val bucketPerFrame = bars.toDouble() / (durationUs / 1_000_000.0 * sampleRate)
                                var frame = 0
                                while (frame < frames) {
                                    var m = 0
                                    for (c in 0 until channels) {
                                        val v = abs(pcm.short.toInt())
                                        if (v > m) m = v
                                    }
                                    val b = (bucketBase + frame * bucketPerFrame).toInt().coerceIn(0, bars - 1)
                                    val f = m / 32768f
                                    if (f > sums[b]) sums[b] = f
                                    counts[b]++
                                    if (f > maxPeak) maxPeak = f
                                    frame++
                                }
                                lastPosUs = info.presentationTimeUs + (frames * 1_000_000L / sampleRate)
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                    if (!coroutineContext.isActive) return@runCatching null
                    if (maxPeak <= 0.01f) return@runCatching null
                    // normalize + gentle floor so quiet parts stay visible
                    FloatArray(bars) { i ->
                        val v = if (counts[i] > 0) sums[i] / maxPeak else 0f
                        (0.06f + 0.94f * v).coerceIn(0.06f, 1f)
                    }
                } finally {
                    runCatching { decoder?.stop() }; runCatching { decoder?.release() }
                    extractor.release()
                }
            }.getOrNull()
            peaks?.let { save(context, song.id, it) }
            peaks
        }
}
