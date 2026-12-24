package ava.music.data

import android.content.Context
import java.io.File

/**
 * Lyrics sources, in priority order:
 * 1. user-edited lyrics saved in the app (filesDir/lyrics/song_<id>.lrc)
 * 2. sidecar .lrc file next to the audio file
 * 3. embedded lyrics (MP3 ID3v2 USLT/SYLT, best-effort)
 * Audio files are never modified.
 */
class LyricsStore(private val context: Context) {
    private val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
    private val onlineDir = File(context.filesDir, "lyrics_online").apply { mkdirs() }

    fun userFile(songId: Long): File = File(dir, "song_$songId.lrc")
    fun hasUserLyrics(songId: Long): Boolean = userFile(songId).exists()

    // ---- online cache (LRCLIB) ----

    fun onlineFile(songId: Long): File = File(onlineDir, "song_$songId.lrc")
    fun onlineMissFile(songId: Long): File = File(onlineDir, "song_$songId.none")

    fun loadCachedOnline(songId: Long): Lyrics? = runCatching {
        val f = onlineFile(songId)
        if (!f.exists()) return null
        val l = LrcParser.parse(f.readText())
        if (l.lines.isNotEmpty()) l.copy(online = true) else null
    }.getOrNull()

    fun hasOnlineMiss(songId: Long): Boolean = onlineMissFile(songId).exists()

    fun saveOnline(songId: Long, lyrics: Lyrics) {
        runCatching { onlineFile(songId).writeText(LrcParser.serialize(lyrics)) }
    }

    fun markOnlineMiss(songId: Long) {
        runCatching { onlineMissFile(songId).writeText("1") }
    }

    fun clearOnlineMiss(songId: Long) { runCatching { onlineMissFile(songId).delete() } }

    fun allOnlineFiles(): List<File> = onlineDir.listFiles()?.filter { it.name.endsWith(".lrc") } ?: emptyList()

    fun restoreOnlineLyrics(fileName: String, text: String): Boolean = runCatching {
        if (!fileName.matches(Regex("song_\\d+\\.lrc"))) return false
        File(onlineDir, fileName).writeText(text)
        true
    }.getOrDefault(false)

    fun saveUser(songId: Long, raw: String) {
        runCatching {
            if (raw.isBlank()) userFile(songId).delete()
            else userFile(songId).writeText(raw)
        }
    }

    fun removeUser(songId: Long) { runCatching { userFile(songId).delete() } }

    fun allLyricFiles(): List<File> = dir.listFiles()?.toList() ?: emptyList()

    fun restoreLyrics(fileName: String, text: String): Boolean = runCatching {
        if (!fileName.matches(Regex("song_\\d+\\.lrc"))) return false
        File(dir, fileName).writeText(text)
        true
    }.getOrDefault(false)

    /** Load lyrics for a song. IO-bound; call from Dispatchers.IO. */
    fun load(song: Song): Lyrics {
        runCatching {
            if (hasUserLyrics(song.id)) {
                val l = LrcParser.parse(userFile(song.id).readText())
                if (l.lines.isNotEmpty()) return l
            }
        }
        runCatching {
            if (song.path.isNotEmpty()) {
                val base = song.path.substringBeforeLast('.', song.path)
                for (ext in listOf(".lrc", ".LRC", ".txt")) {
                    val f = File(base + ext)
                    if (f.exists() && f.length() < 512 * 1024) {
                        val l = LrcParser.parse(f.readText())
                        if (l.lines.isNotEmpty()) return l
                    }
                }
            }
        }
        runCatching {
            if (song.path.isNotEmpty() && song.path.endsWith(".mp3", true)) {
                val embedded = EmbeddedLyrics.fromMp3(File(song.path))
                if (embedded != null) {
                    val l = LrcParser.parse(embedded)
                    if (l.lines.isNotEmpty()) return l
                }
            }
        }
        loadCachedOnline(song.id)?.let { return it }
        return Lyrics.EMPTY
    }
}

/**
 * Minimal, defensive ID3v2.3/2.4 reader for unsynchronized (USLT) and
 * synchronized (SYLT) lyrics frames. Pure bytes — never throws.
 */
object EmbeddedLyrics {
    fun fromMp3(file: java.io.File): String? = runCatching {
        if (!file.exists() || file.length() < 10) return null
        file.inputStream().use { input ->
            val header = ByteArray(10)
            if (input.read(header) != 10) return null
            if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
            val version = header[3].toInt()
            if (version < 3 || version > 4) return null
            val flags = header[5].toInt()
            val size = synchsafe(header, 6)
            if (size <= 0 || size > 20 * 1024 * 1024) return null
            val body = ByteArray(size)
            var read = 0
            while (read < size) {
                val n = input.read(body, read, size - read)
                if (n <= 0) break
                read += n
            }
            var pos = if (flags and 0x40 != 0) synchsafe(body, 0) + 4 else 0 // extended header
            while (pos + 10 <= read) {
                val id = String(body, pos, 4, Charsets.ISO_8859_1)
                if (!id[0].isLetterOrDigit()) break // padding reached
                val frameSize = if (version == 4) synchsafe(body, pos + 4) else beInt(body, pos + 4)
                if (frameSize <= 0 || pos + 10 + frameSize > read) break
                if (id == "USLT" || id == "SYLT") {
                    val text = decodeLyricsFrame(body, pos + 10, frameSize, id == "SYLT")
                    if (!text.isNullOrBlank()) return text
                }
                pos += 10 + frameSize
            }
            null
        }
    }.getOrNull()

    private fun decodeLyricsFrame(b: ByteArray, start: Int, len: Int, sylt: Boolean): String? = runCatching {
        if (len < 5) return null
        val encoding = b[start].toInt()
        var p = start + 4 // encoding + language(3)
        // content descriptor (null-terminated), then lyrics text
        if (encoding == 0 || encoding == 3) {
            while (p < start + len && b[p] != 0.toByte()) p++
            p++
        } else {
            while (p + 1 < start + len && !(b[p] == 0.toByte() && b[p + 1] == 0.toByte())) p += 2
            p += 2
        }
        if (p >= start + len) return null
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        if (sylt) {
            // SYLT: pairs of (text chunk, 4-byte timestamp). Rebuild LRC lines.
            val sb = StringBuilder()
            var i = p
            while (i < start + len) {
                val textStart = i
                val text: String
                if (encoding == 1 || encoding == 2) {
                    while (i + 1 < start + len && !(b[i] == 0.toByte() && b[i + 1] == 0.toByte())) i += 2
                    text = String(b, textStart, i - textStart, charset)
                    i += 2
                } else {
                    while (i < start + len && b[i] != 0.toByte()) i++
                    text = String(b, textStart, i - textStart, charset)
                    i++
                }
                if (i + 4 > start + len) break
                val ts = beInt(b, i); i += 4
                if (text.isNotEmpty()) {
                    val min = ts / 60000; val sec = (ts % 60000) / 1000; val cs = (ts % 1000) / 10
                    sb.append("[%02d:%02d.%02d]".format(min, sec, cs)).appendLine(text)
                }
            }
            sb.toString().ifBlank { null }
        } else {
            String(b, p, start + len - p, charset).trim('\u0000', ' ', '\n', '\r').ifBlank { null }
        }
    }.getOrNull()

    private fun synchsafe(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0x7F) shl 21) or ((b[o + 1].toInt() and 0x7F) shl 14) or
            ((b[o + 2].toInt() and 0x7F) shl 7) or (b[o + 3].toInt() and 0x7F)

    private fun beInt(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 24) or ((b[o + 1].toInt() and 0xFF) shl 16) or
            ((b[o + 2].toInt() and 0xFF) shl 8) or (b[o + 3].toInt() and 0xFF)
}