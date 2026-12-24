package ava.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Favorites, playlists, recently played and recent searches — persisted, exposed as flows. */
class LibraryStore(context: Context) {
    private val prefs = context.getSharedPreferences("ava_library", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(PlaylistCodec.decodeIds(prefs.getString(KEY_FAV, null)))
    val favorites: StateFlow<Set<Long>> = _favorites

    private val _playlists = MutableStateFlow(PlaylistCodec.decode(prefs.getString(KEY_PLAYLISTS, null)))
    val playlists: StateFlow<List<Playlist>> = _playlists

    private val _recentPlayed = MutableStateFlow(PlaylistCodec.decodeIdList(prefs.getString(KEY_RECENT_PLAYED, null)))
    val recentPlayed: StateFlow<List<Long>> = _recentPlayed

    private val _recentSearches = MutableStateFlow(PlaylistCodec.decodeStrings(prefs.getString(KEY_RECENT_SEARCHES, null)))
    val recentSearches: StateFlow<List<String>> = _recentSearches

    fun toggleFavorite(songId: Long) {
        _favorites.update { if (songId in it) it - songId else it + songId }
        prefs.edit().putString(KEY_FAV, PlaylistCodec.encodeIds(_favorites.value)).apply()
    }

    fun createPlaylist(name: String): Playlist? {
        val clean = PlaylistCodec.sanitizeName(name)
        if (clean.isEmpty()) return null
        val now = System.currentTimeMillis()
        val maxExisting = _playlists.value.maxOfOrNull { it.id } ?: 0L
        val playlist = Playlist(
            id = maxOf(now, maxExisting + 1),
            name = clean,
            songIds = emptyList(),
            createdAt = now,
        )
        _playlists.update { it + playlist }
        persistPlaylists()
        return playlist
    }

    fun renamePlaylist(id: Long, name: String) {
        val clean = PlaylistCodec.sanitizeName(name)
        if (clean.isEmpty()) return
        _playlists.update { list -> list.map { if (it.id == id) it.copy(name = clean) else it } }
        persistPlaylists()
    }

    fun deletePlaylist(id: Long) {
        _playlists.update { list -> list.filterNot { it.id == id } }
        persistPlaylists()
    }

    /** Lock/unlock a private playlist (the PIN itself lives in LockStore, never here). */
    fun setLocked(id: Long, locked: Boolean) {
        _playlists.update { list -> list.map { if (it.id == id) it.copy(locked = locked) else it } }
        persistPlaylists()
    }

    fun lockAll() {
        _playlists.update { list -> list.map { it.copy(locked = true) } }
        persistPlaylists()
    }

    /** Returns false if the song is already in the playlist. */
    fun addToPlaylist(id: Long, songId: Long): Boolean {
        val current = _playlists.value.find { it.id == id } ?: return false
        if (songId in current.songIds) return false
        _playlists.update { list ->
            list.map { if (it.id == id) it.copy(songIds = it.songIds + songId) else it }
        }
        persistPlaylists()
        return true
    }

    fun removeFromPlaylist(id: Long, songId: Long) {
        _playlists.update { list ->
            list.map { if (it.id == id) it.copy(songIds = it.songIds.filterNot { s -> s == songId }) else it }
        }
        persistPlaylists()
    }

    fun recordPlayed(songId: Long) {
        _recentPlayed.update { RecentList.touch(it, songId) }
        prefs.edit().putString(KEY_RECENT_PLAYED, PlaylistCodec.encodeIdList(_recentPlayed.value)).apply()
    }

    fun recordSearch(query: String) {
        _recentSearches.update { RecentList.touchString(it, query) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, PlaylistCodec.encodeStrings(_recentSearches.value)).apply()
    }

    fun clearSearches() {
        _recentSearches.value = emptyList()
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    /** Restore everything from a backup (replaces current data). */
    fun importAll(
        playlists: List<Playlist>,
        favorites: Set<Long>,
        recentPlayed: List<Long>,
        recentSearches: List<String>,
    ) {
        _playlists.value = playlists
        _favorites.value = favorites
        _recentPlayed.value = recentPlayed
        _recentSearches.value = recentSearches
        prefs.edit()
            .putString(KEY_PLAYLISTS, PlaylistCodec.encode(playlists))
            .putString(KEY_FAV, PlaylistCodec.encodeIds(favorites))
            .putString(KEY_RECENT_PLAYED, PlaylistCodec.encodeIdList(recentPlayed))
            .putString(KEY_RECENT_SEARCHES, PlaylistCodec.encodeStrings(recentSearches))
            .apply()
    }

    private fun persistPlaylists() {
        prefs.edit().putString(KEY_PLAYLISTS, PlaylistCodec.encode(_playlists.value)).apply()
    }

    companion object {
        private const val KEY_FAV = "favorites"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_RECENT_PLAYED = "recent_played"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
    }
}