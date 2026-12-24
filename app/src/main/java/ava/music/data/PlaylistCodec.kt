package ava.music.data

data class Playlist(
    val id: Long,
    val name: String,
    val songIds: List<Long>,
    val createdAt: Long,
    /** Private playlist: hidden behind biometric/PIN lock (v6.1). */
    val locked: Boolean = false,
)

/**
 * Tiny line-based codec (no reflection, no JSON dependency):
 * one playlist per line: id \t name \t createdAt \t comma-separated song ids
 * [\t locked flag]. Older 4-field lines (v6.0 backups) decode unchanged.
 * Names are sanitized to never contain tabs/newlines. Fully JVM-testable.
 */
object PlaylistCodec {

    fun sanitizeName(name: String): String =
        name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    fun encode(playlists: List<Playlist>): String =
        playlists.joinToString("\n") { p ->
            "${p.id}\t${sanitizeName(p.name)}\t${p.createdAt}\t${p.songIds.joinToString(",")}\t${if (p.locked) 1 else 0}"
        }

    fun decode(raw: String?): List<Playlist> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            runCatching {
                val parts = line.split('\t')
                if (parts.size < 4) return@runCatching null
                val ids = parts[3].split(',').mapNotNull { it.toLongOrNull() }
                Playlist(parts[0].toLong(), parts[1], ids, parts[2].toLong(), parts.getOrNull(4) == "1")
            }.getOrNull()
        }.toList()
    }

    fun encodeIds(ids: Set<Long>): String = ids.joinToString(",")

    fun decodeIds(raw: String?): Set<Long> =
        raw?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

    fun encodeIdList(ids: List<Long>): String = ids.joinToString(",")

    fun decodeIdList(raw: String?): List<Long> =
        raw?.split(',')?.mapNotNull { it.toLongOrNull() } ?: emptyList()

    fun encodeStrings(items: List<String>): String =
        items.joinToString("\n") { sanitizeName(it) }

    fun decodeStrings(raw: String?): List<String> =
        raw?.lineSequence()?.map { it.trim() }?.filter { it.isNotEmpty() }?.toList() ?: emptyList()
}

/** Pure MRU list helpers, unit-testable. */
object RecentList {
    fun touch(ids: List<Long>, id: Long, cap: Int = 12): List<Long> =
        (listOf(id) + ids.filter { it != id }).take(cap)

    fun touchString(items: List<String>, item: String, cap: Int = 8): List<String> {
        val clean = PlaylistCodec.sanitizeName(item)
        if (clean.isEmpty()) return items
        return (listOf(clean) + items.filter { !it.equals(clean, ignoreCase = true) }).take(cap)
    }
}