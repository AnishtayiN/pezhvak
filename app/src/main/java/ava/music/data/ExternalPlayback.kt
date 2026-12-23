package ava.music.data

/** Pure helpers for playing files opened from other apps — JVM-testable. */
object ExternalPlayback {

    private val AUDIO_EXTENSIONS = listOf(".mp3", ".flac", ".wav", ".ogg", ".oga", ".m4a", ".aac", ".opus", ".m4b")

    /** Human-friendly title from a file name: drops folders/extension, tidy separators. */
    fun titleFromFileName(raw: String?): String {
        var name = raw?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
        val lower = name.lowercase()
        for (ext in AUDIO_EXTENSIONS) {
            if (lower.endsWith(ext)) {
                name = name.dropLast(ext.length)
                break
            }
        }
        name = name.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        return name.ifEmpty { "آهنگ" }
    }

    /** Library matching for voice / assistant play-from-search. Blank query = whole library. */
    fun matchSongs(songs: List<Song>, query: String): List<Song> {
        val q = query.trim()
        if (q.isEmpty()) return songs
        return songs.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
    }
}