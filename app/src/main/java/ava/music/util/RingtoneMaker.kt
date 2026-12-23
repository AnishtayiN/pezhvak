package ava.music.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import ava.music.data.Song
import java.io.File
import java.io.RandomAccessFile

/**
 * Ringtone maker: trims a segment of a song into a new audio file WITHOUT
 * touching the original, then offers it as ringtone/notification/alarm.
 * MP3: frame-accurate stream copy. M4A/AAC: MediaExtractor + MediaMuxer copy.
 */
object RingtoneMaker {

    sealed interface Result {
        data class Ok(val uri: Uri) : Result
        data object NeedWriteSettings : Result
        data class Error(val messageFa: String) : Result
    }

    /** Trim [startMs, endMs] (max 60s) into cacheDir/ringtone/. Null on failure. */
    fun trim(context: Context, song: Song, startMs: Long, endMs: Long): File? = runCatching {
        val dur = (endMs - startMs).coerceIn(1000, 60_000)
        val dir = File(context.cacheDir, "ringtone").apply { mkdirs() }
        val lower = song.path.lowercase()
        when {
            lower.endsWith(".mp3") -> {
                val out = File(dir, "pezhvak_ring_${song.id}.mp3")
                if (copyMp3Segment(File(song.path), out, startMs, startMs + dur)) out else null
            }
            lower.endsWith(".m4a") || lower.endsWith(".aac") || lower.endsWith(".mp4") -> {
                val out = File(dir, "pezhvak_ring_${song.id}.m4a")
                if (muxSegment(song.path, out, startMs, startMs + dur)) out else null
            }
            else -> null
        }
    }.getOrNull()

    /** Publish the trimmed file to MediaStore and set it as the default sound. */
    fun setAs(context: Context, file: File, type: Int): Result {
        if (!Settings.System.canWrite(context)) return Result.NeedWriteSettings
        return runCatching {
            val mime = if (file.name.endsWith(".mp3")) "audio/mpeg" else "audio/mp4"
            val uri: Uri
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Audio.Media.MIME_TYPE, mime)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                    put(MediaStore.Audio.Media.IS_RINGTONE, type == RingtoneManager.TYPE_RINGTONE)
                    put(MediaStore.Audio.Media.IS_NOTIFICATION, type == RingtoneManager.TYPE_NOTIFICATION)
                    put(MediaStore.Audio.Media.IS_ALARM, type == RingtoneManager.TYPE_ALARM)
                }
                uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.Error("ذخیره فایل زنگ ممکن نشد.")
                context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                    ?: return Result.Error("ذخیره فایل زنگ ممکن نشد.")
            } else {
                @Suppress("DEPRECATION")
                val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES)
                publicDir.mkdirs()
                val target = File(publicDir, file.name)
                file.copyTo(target, overwrite = true)
                uri = Uri.fromFile(target)
                android.media.MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
            }
            RingtoneManager.setActualDefaultRingtoneUri(context, type, uri)
            Result.Ok(uri)
        }.getOrElse { Result.Error("تنظیم زنگ ممکن نشد: ${it.message ?: "خطای ناشناس"}") }
    }

    // ---- MP3 frame-accurate copy (no re-encode) ----

    private fun copyMp3Segment(src: File, out: File, startMs: Long, endMs: Long): Boolean = runCatching {
        RandomAccessFile(src, "r").use { raf ->
            var pos = skipId3(raf)
            raf.seek(pos)
            out.outputStream().use { o ->
                var timeMs = 0L
                val header = ByteArray(4)
                while (pos < raf.length() && timeMs < endMs) {
                    raf.seek(pos)
                    if (raf.read(header) != 4) break
                    val h0 = header[0].toInt() and 0xFF
                    val h1 = header[1].toInt() and 0xFF
                    val h2 = header[2].toInt() and 0xFF
                    if (h0 != 0xFF || (h1 and 0xE0) != 0xE0) { pos++; timeMs = estimateResync(timeMs); continue }
                    val versionBits = (h1 shr 3) and 0x03
                    val layerBits = (h1 shr 1) and 0x03
                    if (versionBits == 1 || layerBits == 0) { pos++; continue }
                    val mpeg1 = versionBits == 3
                    val bitrateIdx = (h2 shr 4) and 0x0F
                    val srIdx = (h2 shr 2) and 0x03
                    val padding = (h2 shr 1) and 0x01
                    if (bitrateIdx == 0 || bitrateIdx == 15 || srIdx == 3) { pos++; continue }
                    val bitrates = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
                    val ratesMpeg1 = intArrayOf(44100, 48000, 32000)
                    val bitrate = bitrates[bitrateIdx] * 1000
                    val sampleRate = if (mpeg1) ratesMpeg1[srIdx] else ratesMpeg1[srIdx] / 2
                    val samplesPerFrame = if (mpeg1) 1152 else 576
                    val frameSize = (samplesPerFrame / 8 * bitrate / sampleRate) + padding
                    if (frameSize <= 4) { pos++; continue }
                    val frameDur = samplesPerFrame * 1000L / sampleRate
                    val frameEnd = timeMs + frameDur
                    if (frameEnd > startMs && timeMs < endMs) {
                        val buf = ByteArray(frameSize)
                        raf.seek(pos)
                        if (raf.read(buf) == frameSize) o.write(buf)
                    }
                    timeMs = frameEnd
                    pos += frameSize
                }
            }
        }
        out.length() > 0
    }.getOrDefault(false)

    private fun estimateResync(t: Long): Long = t // time only advances on valid frames

    private fun skipId3(raf: RandomAccessFile): Long {
        val head = ByteArray(10)
        if (raf.read(head) != 10) return 0
        if (head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
            val size = ((head[6].toInt() and 0x7F) shl 21) or ((head[7].toInt() and 0x7F) shl 14) or
                ((head[8].toInt() and 0x7F) shl 7) or (head[9].toInt() and 0x7F)
            return 10L + size
        }
        return 0
    }

    // ---- AAC/M4A sample copy ----

    private fun muxSegment(path: String, out: File, startMs: Long, endMs: Long): Boolean = runCatching {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(path)
            var track = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) { track = i; break }
            }
            if (track < 0) return false
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(format)
            muxer.start()
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buffer = java.nio.ByteBuffer.allocate(256 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            var firstTs = -1L
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val ts = extractor.sampleTime
                if (ts > endMs * 1000) break
                if (firstTs < 0) firstTs = ts
                val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                info.set(0, size, ts - firstTs, flags)
                muxer.writeSampleData(outTrack, buffer, info)
                extractor.advance()
            }
            muxer.stop()
            out.length() > 0
        } finally {
            runCatching { muxer?.release() }
            extractor.release()
        }
    }.getOrDefault(false)
}