package ava.music.data

/**
 * Plain-text backup payload codec (playlists, favorites, recents, settings,
 * stats, tags). Covers and lyrics travel as separate zip entries.
 * Pure & JVM-testable.
 */
object BackupCodec {
    const val MAGIC = "PEZHVAK_BACKUP_V1"

    data class Payload(
        val playlists: List<Playlist>,
        val favorites: Set<Long>,
        val recentPlayed: List<Long>,
        val recentSearches: List<String>,
        val settingsLines: List<String>,
        val statsText: String,
        val tagsText: String,
        val themesText: String = "",
    )

    fun encode(p: Payload): String = buildString {
        appendLine(MAGIC)
        appendLine("PLAYLISTS\t${PlaylistCodec.encode(p.playlists).replace("\n", "\\n")}")
        appendLine("FAV\t${PlaylistCodec.encodeIds(p.favorites)}")
        appendLine("RECENT_PLAYED\t${PlaylistCodec.encodeIdList(p.recentPlayed)}")
        appendLine("RECENT_SEARCHES\t${PlaylistCodec.encodeStrings(p.recentSearches).replace("\n", "\\n")}")
        p.settingsLines.forEach { appendLine("SETTING\t$it") }
        p.statsText.lineSequence().filter { it.isNotBlank() }.forEach { appendLine("STATS_LINE\t$it") }
        p.tagsText.lineSequence().filter { it.isNotBlank() }.forEach { appendLine("TAGS_LINE\t$it") }
        p.themesText.lineSequence().filter { it.isNotBlank() }.forEach { appendLine("THEMES_LINE\t$it") }
    }

    fun decode(raw: String): Payload? {
        val lines = raw.lineSequence().toList()
        if (lines.firstOrNull()?.trim() != MAGIC) return null
        var playlists = emptyList<Playlist>()
        var fav = emptySet<Long>()
        var recentPlayed = emptyList<Long>()
        var recentSearches = emptyList<String>()
        val settings = mutableListOf<String>()
        val stats = StringBuilder()
        val tags = StringBuilder()
        val themes = StringBuilder()
        lines.drop(1).forEach { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@forEach
            val key = line.substring(0, tab)
            val value = line.substring(tab + 1)
            when (key) {
                "PLAYLISTS" -> playlists = PlaylistCodec.decode(value.replace("\\n", "\n"))
                "FAV" -> fav = PlaylistCodec.decodeIds(value)
                "RECENT_PLAYED" -> recentPlayed = PlaylistCodec.decodeIdList(value)
                "RECENT_SEARCHES" -> recentSearches = PlaylistCodec.decodeStrings(value.replace("\\n", "\n"))
                "SETTING" -> settings.add(value)
                "STATS_LINE" -> stats.appendLine(value)
                "TAGS_LINE" -> tags.appendLine(value)
                "THEMES_LINE" -> themes.appendLine(value)
            }
        }
        return Payload(playlists, fav, recentPlayed, recentSearches, settings, stats.toString(), tags.toString(), themes.toString())
    }
}