package ava.music.util

import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import ava.music.data.Song
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp

/** Pure center-cut DSP shared by the live processor and offline export. Testable. */
object CenterCut {
    /**
     * In-place stereo center cut of [frames] frames in [buf] (interleaved 16-bit).
     * [lp] is a 1-element low-pass state carried across chunks.
     */
    fun processChunk(buf: ShortArray, frames: Int, strength: Float, sampleRate: Int, lp: FloatArray) {
        val a = exp(-2.0 * Math.PI * 180.0 / sampleRate).toFloat()
        val g = strength.coerceIn(0f, 1f)
        for (i in 0 until frames) {
            val l = buf[i * 2].toFloat()
            val r = buf[i * 2 + 1].toFloat()
            val mid = (l + r) * 0.5f
            lp[0] = a * lp[0] + (1f - a) * mid
            val cut = g * (mid - lp[0])
            buf[i * 2] = (l - cut).coerceIn(-32768f, 32767f).toInt().toShort()
            buf[i * 2 + 1] = (r - cut).coerceIn(-32768f, 32767f).toInt().toShort()
        }
    }
}

/**
 * Offline audio processing without touching the original file:
 * decode a segment → optional vocal cut / fade / normalize → AAC (.m4a).
 * Used by the karaoke copy and the ringtone trimmer's fade/normalize mode.
 */
object AudioProcessing {

    /** Streams a processed segment into [out] (AAC in MP4). Returns true on success. */
    fun transcode(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        vocalStrength: Float?,   // null = keep vocals
        fadeInMs: Long,
        fadeOutMs: Long,
        normalizeGain: Float,    // 1f = off
        out: File,
    ): Boolean = runCatching {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) { track = i; break }
            }
            if (track < 0) return false
            extractor.selectTrack(track)
            val inFormat = extractor.getTrackFormat(track)
            val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtMost(2)
            val totalMs = ((endMs - startMs).coerceAtLeast(500)).toFloat()

            decoder = MediaCodec.createDecoderByType(mime)
            if (Build.VERSION.SDK_INT >= 24) {
                runCatching { inFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) }
            }
            decoder.configure(inFormat, null, null, 0)
            decoder.start()

            encoder = MediaCodec.createEncoderByType("audio/mp4a-latm")
            val encFormat = MediaFormat.createAudioFormat("audio/mp4a-latm", sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var muxTrack = -1
            var muxStarted = false

            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val firstSampleUs = extractor.sampleTime.coerceAtLeast(0)
            var skipFrames = ((startMs * 1000 - firstSampleUs) * sampleRate / 1_000_000).coerceAtLeast(0)

            val lp = floatArrayOf(0f)
            var frameIndex = 0L
            val totalFrames = (totalMs * sampleRate / 1000f).toLong().coerceAtLeast(1)
            var inputDone = false
            var decoderDone = false
            var encoderDone = false
            val info = MediaCodec.BufferInfo()
            val chunk = ShortArray(8192)

            while (!encoderDone) {
                // 1) feed compressed samples
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(2000)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val ts = extractor.sampleTime
                        if (ts < 0 || ts > endMs * 1000) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, size, ts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                // 2) drain PCM, process, feed encoder
                if (!decoderDone) {
                    val outIdx = decoder.dequeueOutputBuffer(info, 2000)
                    if (outIdx >= 0) {
                        val pcm = decoder.getOutputBuffer(outIdx)!!
                        pcm.order(ByteOrder.LITTLE_ENDIAN)
                        if (info.size > 0) {
                            var remaining = info.size / 2
                            var offset = info.offset / 2
                            pcm.position(info.offset)
                            while (remaining > 0) {
                                // skip pre-roll before the exact start
                                if (skipFrames > 0) {
                                    val skipSamples = (skipFrames * channels).coerceAtMost(remaining.toLong()).toInt()
                                    pcm.position(pcm.position() + skipSamples * 2)
                                    remaining -= skipSamples
                                    offset += skipSamples
                                    skipFrames -= skipSamples / channels
                                    continue
                                }
                                val take = minOf(remaining, chunk.size / channels * channels, ((totalFrames - frameIndex) * channels).coerceAtLeast(0).toInt())
                                if (take <= 0) { remaining = 0; break }
                                for (i in 0 until take) chunk[i] = pcm.short
                                val frames = take / channels
                                if (channels == 2) {
                                    vocalStrength?.let { CenterCut.processChunk(chunk, frames, it, sampleRate, lp) }
                                }
                                applyGain(chunk, frames, channels, frameIndex, totalFrames, sampleRate, fadeInMs, fadeOutMs, normalizeGain)
                                feedEncoder(encoder, chunk, take, frameIndex, sampleRate, channels)
                                frameIndex += frames
                                remaining -= take
                                offset += take
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            decoderDone = true
                            signalEncoderEos(encoder, frameIndex, sampleRate)
                        }
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = decoder.outputFormat
                        runCatching {
                            val sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            val ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtMost(2)
                            if (sr != sampleRate || ch != channels) {
                                // rare; restart with the real format
                                sampleRate = sr; channels = ch
                            }
                        }
                    }
                }
                // 3) drain encoder → muxer
                val encIdx = encoder.dequeueOutputBuffer(info, 2000)
                if (encIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    muxTrack = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxStarted = true
                } else if (encIdx >= 0) {
                    val buf = encoder.getOutputBuffer(encIdx)!!
                    if (info.size > 0 && muxStarted && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        muxer.writeSampleData(muxTrack, buf, info)
                    }
                    encoder.releaseOutputBuffer(encIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) encoderDone = true
                }
            }
            muxer.stop()
            out.length() > 0
        } finally {
            runCatching { decoder?.stop() }; runCatching { decoder?.release() }
            runCatching { encoder?.stop() }; runCatching { encoder?.release() }
            runCatching { muxer?.release() }
            extractor.release()
        }
    }.getOrDefault(false)

    private fun applyGain(
        buf: ShortArray, frames: Int, channels: Int, frameIndex: Long, totalFrames: Long,
        sampleRate: Int, fadeInMs: Long, fadeOutMs: Long, normalizeGain: Float,
    ) {
        val fadeInFrames = fadeInMs * sampleRate / 1000
        val fadeOutFrames = fadeOutMs * sampleRate / 1000
        for (i in 0 until frames) {
            val pos = frameIndex + i
            var g = normalizeGain
            if (fadeInFrames > 0 && pos < fadeInFrames) g *= pos.toFloat() / fadeInFrames
            val fromEnd = totalFrames - pos
            if (fadeOutFrames > 0 && fromEnd < fadeOutFrames) g *= (fromEnd.toFloat() / fadeOutFrames).coerceIn(0f, 1f)
            if (g != 1f) {
                for (c in 0 until channels) {
                    val idx = i * channels + c
                    buf[idx] = (buf[idx] * g).coerceIn(-32768f, 32767f).toInt().toShort()
                }
            }
        }
    }

    private fun feedEncoder(encoder: MediaCodec, chunk: ShortArray, samples: Int, frameIndex: Long, sampleRate: Int, channels: Int) {
        var written = 0
        while (written < samples) {
            val idx = encoder.dequeueInputBuffer(5000)
            if (idx < 0) continue
            val buf = encoder.getInputBuffer(idx)!!.order(ByteOrder.LITTLE_ENDIAN)
            buf.clear()
            val take = minOf(samples - written, buf.capacity() / 2)
            for (i in 0 until take) buf.putShort(chunk[written + i])
            val pts = (frameIndex + written / channels) * 1_000_000L / sampleRate
            encoder.queueInputBuffer(idx, 0, take * 2, pts, 0)
            written += take
        }
    }

    private fun signalEncoderEos(encoder: MediaCodec, frameIndex: Long, sampleRate: Int) {
        while (true) {
            val idx = encoder.dequeueInputBuffer(5000)
            if (idx >= 0) {
                val pts = frameIndex * 1_000_000L / sampleRate
                encoder.queueInputBuffer(idx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                return
            }
        }
    }

    /** Quick decode pass to find the segment peak (for normalize). 0 on failure. */
    fun peakOf(context: Context, uri: Uri, startMs: Long, endMs: Long): Float = runCatching {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) { track = i; break }
            }
            if (track < 0) return 0f
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            if (Build.VERSION.SDK_INT >= 24) {
                runCatching { format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) }
            }
            decoder.configure(format, null, null, 0)
            decoder.start()
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var peak = 0
            var inputDone = false
            val info = MediaCodec.BufferInfo()
            while (true) {
                if (!inputDone) {
                    val idx = decoder.dequeueInputBuffer(2000)
                    if (idx >= 0) {
                        val ts = extractor.sampleTime
                        if (ts < 0 || ts > endMs * 1000) {
                            decoder.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val size = extractor.readSampleData(decoder.getInputBuffer(idx)!!, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(idx, 0, size, ts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = decoder.dequeueOutputBuffer(info, 2000)
                if (outIdx >= 0) {
                    if (info.size > 0) {
                        val pcm = decoder.getOutputBuffer(outIdx)!!.order(ByteOrder.LITTLE_ENDIAN)
                        pcm.position(info.offset)
                        val samples = info.size / 2
                        for (i in 0 until samples) {
                            val v = kotlin.math.abs(pcm.short.toInt())
                            if (v > peak) peak = v
                        }
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            peak / 32768f
        } finally {
            runCatching { decoder?.stop() }; runCatching { decoder?.release() }
            extractor.release()
        }
    }.getOrDefault(0f)

    /** Save a karaoke (vocal-cut) copy to Music/Pezhvak. Original untouched. */
    fun saveKaraokeCopy(context: Context, song: Song, strength: Float): Uri? = runCatching {
        val dir = File(context.cacheDir, "karaoke").apply { mkdirs() }
        val out = File(dir, "karaoke_${song.id}.m4a")
        val ok = transcode(context, song.contentUri, 0, song.durationMs.coerceAtLeast(1000), strength, 0, 0, 1f, out)
        if (!ok) return null
        val name = "${song.title} (کارائوکه).m4a"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Pezhvak")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            context.contentResolver.openOutputStream(uri)?.use { o -> out.inputStream().use { it.copyTo(o) } } ?: return null
            uri
        } else {
            @Suppress("DEPRECATION")
            val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Pezhvak")
            publicDir.mkdirs()
            val target = File(publicDir, name)
            out.copyTo(target, overwrite = true)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("audio/mp4"), null)
            Uri.fromFile(target)
        }
    }.getOrNull()
}
