package ava.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-app tag overrides (title/artist/album). Stored only in the app database;
 * audio files are NEVER modified.
 */
class TagStore(context: Context) {
    private val prefs = context.getSharedPreferences("pezhvak_tags", Context.MODE_PRIVATE)

    data class Tags(val title: String, val artist: String, val album: String)

    private val _overrides = MutableStateFlow(decode(prefs.getString(KEY, null)))
    val overrides: StateFlow<Map<Long, Tags>> = _overrides

    fun set(songId: Long, tags: Tags) {
        _overrides.value = _overrides.value + (songId to tags)
        persist()
    }

    fun remove(songId: Long) {
        _overrides.value = _overrides.value - songId
        persist()
    }

    /** Apply overrides to a scanned list (pure function of the current map). */
    fun apply(songs: List<Song>): List<Song> {
        val o = _overrides.value
        if (o.isEmpty()) return songs
        return songs.map { s ->
            o[s.id]?.let { s.copy(title = it.title, artist = it.artist, album = it.album) } ?: s
        }
    }

    fun exportText(): String = _overrides.value.entries.joinToString("\n") { (id, t) ->
        "TAG\t$id\t${PlaylistCodec.sanitizeName(t.title)}\t${PlaylistCodec.sanitizeName(t.artist)}\t${PlaylistCodec.sanitizeName(t.album)}"
    }

    fun importText(raw: String) {
        val m = _overrides.value.toMutableMap()
        raw.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size == 5 && p[0] == "TAG") {
                runCatching { m[p[1].toLong()] = Tags(p[2], p[3], p[4]) }
            }
        }
        _overrides.value = m
        persist()
    }

    private fun persist() { prefs.edit().putString(KEY, encode(_overrides.value)).apply() }

    companion object {
        private const val KEY = "overrides"
        fun encode(m: Map<Long, Tags>): String = m.entries.joinToString("\n") { (id, t) ->
            "$id\t${PlaylistCodec.sanitizeName(t.title)}\t${PlaylistCodec.sanitizeName(t.artist)}\t${PlaylistCodec.sanitizeName(t.album)}"
        }
        fun decode(raw: String?): Map<Long, Tags> =
            raw?.lineSequence()?.mapNotNull { line ->
                val p = line.split('\t')
                if (p.size == 4) runCatching { p[0].toLong() to Tags(p[1], p[2], p[3]) }.getOrNull() else null
            }?.toMap() ?: emptyMap()
    }
}