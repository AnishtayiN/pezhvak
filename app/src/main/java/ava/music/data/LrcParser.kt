package ava.music.data

/** A single lyrics line. [timeMs] < 0 means unsynced (plain text line). */
data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(val lines: List<LyricLine>, val online: Boolean = false) {
    val synced: Boolean get() = lines.any { it.timeMs >= 0 }
    companion object { val EMPTY = Lyrics(emptyList()) }
}

/**
 * Pure LRC parser/serializer — JVM-testable.
 * Supports [mm:ss.xx], multiple timestamps per line, [offset:+/-ms],
 * and plain unsynced text. Metadata tags ([ar:], [ti:], …) are skipped.
 */
object LrcParser {

    private val TIME = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val OFFSET = Regex("\\[offset:([+-]?\\d+)]", RegexOption.IGNORE_CASE)
    private val META = Regex("^\\[[a-zA-Z#]+:.*]$")

    fun parse(raw: String?): Lyrics {
        if (raw.isNullOrBlank()) return Lyrics.EMPTY
        var offset = 0L
        OFFSET.find(raw)?.let { offset = it.groupValues[1].toLongOrNull() ?: 0L }
        val lines = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val times = TIME.findAll(trimmed).map { m ->
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val fracRaw = m.groupValues[3]
                val frac = when (fracRaw.length) {
                    1 -> fracRaw.toLong() * 100
                    2 -> fracRaw.toLong() * 10
                    3 -> fracRaw.toLong()
                    else -> 0L
                }
                (min * 60 + sec) * 1000 + frac
            }.toList()
            val text = TIME.replace(trimmed, "").trim()
            if (times.isEmpty()) {
                if (!META.matches(trimmed) && text.isNotEmpty()) lines.add(LyricLine(-1, text))
            } else {
                times.forEach { t -> lines.add(LyricLine((t + offset).coerceAtLeast(0), text)) }
            }
        }
        val hasSynced = lines.any { it.timeMs >= 0 }
        val sorted = if (hasSynced) lines.sortedBy { it.timeMs } else lines
        return Lyrics(sorted)
    }

    /** Serialize back to LRC (used by the tap-sync editor). */
    fun serialize(lyrics: Lyrics): String = buildString {
        lyrics.lines.forEach { line ->
            if (line.timeMs >= 0) {
                val total = line.timeMs
                val min = total / 60000
                val sec = (total % 60000) / 1000
                val cs = (total % 1000) / 10
                append("[%02d:%02d.%02d]".format(min, sec, cs))
            }
            appendLine(line.text)
        }
    }

    /** Index of the active line at [positionMs], or -1. Pure & testable. */
    fun activeIndex(lyrics: Lyrics, positionMs: Long): Int {
        if (!lyrics.synced) return -1
        var idx = -1
        for (i in lyrics.lines.indices) {
            val t = lyrics.lines[i].timeMs
            if (t in 0..positionMs) idx = i else if (t > positionMs) break
        }
        return idx
    }
}