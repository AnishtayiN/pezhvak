package ava.music.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import ava.music.App
import ava.music.data.ExternalPlayback
import ava.music.data.Playlist
import ava.music.data.ScanUpdate
import ava.music.data.Song
import ava.music.data.SongSort
import ava.music.data.SortOrder
import ava.music.playback.SleepTimer
import ava.music.ui.theme.Pink
import ava.music.ui.theme.Violet
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LibraryState {
    data object Scanning : LibraryState
    data object NoPermission : LibraryState
    data object Empty : LibraryState
    data class Error(val messageFa: String) : LibraryState
    data object Ready : LibraryState
}

data class PlayerUi(
    val mediaId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasItems: Boolean = false,
)

/** Dynamic accent colors extracted from the current artwork. */
data class ArtColors(val primary: Color = Violet, val secondary: Color = Pink)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    val settings = app.settingsStore
    val library = app.libraryStore
    val favorites = library.favorites
    val playlists = library.playlists
    val recentSearches = library.recentSearches
    val controller = app.playerConnection.controller

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs

    private val _libraryState = MutableStateFlow<LibraryState>(LibraryState.Scanning)
    val libraryState: StateFlow<LibraryState> = _libraryState

    private val _playerUi = MutableStateFlow(PlayerUi())
    val playerUi: StateFlow<PlayerUi> = _playerUi

    private val _artColors = MutableStateFlow(ArtColors())
    val artColors: StateFlow<ArtColors> = _artColors

    val sleepRemaining = SleepTimer.remainingSec

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    val searchResults: StateFlow<List<Song>> =
        combine(_songs, _searchQuery) { songs, q ->
            if (q.trim().isEmpty()) emptyList()
            else ExternalPlayback.matchSongs(songs, q).take(300)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSongs: StateFlow<List<Song>> =
        combine(_songs, library.recentPlayed) { songs, ids ->
            val byId = songs.associateBy { it.id }
            ids.mapNotNull { byId[it] }.take(12)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Most frequent artists in the library — used as trending search chips. */
    val trendingArtists: StateFlow<List<String>> =
        _songs.map { songs ->
            songs.groupingBy { it.artist }.eachCount().entries
                .filter { it.key != "خواننده ناشناس" }
                .sortedByDescending { it.value }
                .take(6)
                .map { it.key }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    fun notify(msg: String) { _message.value = msg }
    fun consumeMessage() { _message.value = null }

    /** Set when an external file / voice search starts playback and the player should open. */
    private val _openPlayer = MutableStateFlow(false)
    val openPlayer: StateFlow<Boolean> = _openPlayer
    fun consumeOpenPlayer() { _openPlayer.value = false }

    private var scanJob: Job? = null
    private var listener: Player.Listener? = null
    private var listenedController: Player? = null

    val currentSong: Song?
        get() {
            val id = _playerUi.value.mediaId?.toLongOrNull() ?: return null
            return _songs.value.find { it.id == id }
        }

    init {
        rescan()
        viewModelScope.launch {
            settings.sort.collect { order ->
                if (_songs.value.isNotEmpty()) _songs.value = SongSort.sort(_songs.value, order)
            }
        }
        viewModelScope.launch {
            controller.collect { c ->
                listener?.let { listenedController?.removeListener(it) }
                listenedController = null
                if (c != null) {
                    val l = object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) {
                            snapshot()
                        }
                    }
                    c.addListener(l)
                    listener = l
                    listenedController = c
                    snapshot()
                }
            }
        }
        // Lightweight position ticker: only touches state while actually playing.
        viewModelScope.launch {
            while (true) {
                val c = controller.value
                if (c != null && c.isPlaying) {
                    _playerUi.value = _playerUi.value.copy(
                        positionMs = c.currentPosition.coerceAtLeast(0),
                        durationMs = c.duration.coerceAtLeast(0),
                    )
                }
                delay(500)
            }
        }
        // On track change: remember history + extract artwork colors app-wide.
        viewModelScope.launch {
            _playerUi.map { it.mediaId }.distinctUntilChanged().collect { mediaId ->
                val id = mediaId?.toLongOrNull()
                if (id == null) {
                    // External file (opened from another app): default identity colors.
                    if (mediaId != null) _artColors.value = ArtColors()
                    return@collect
                }
                library.recordPlayed(id)
                extractColors(id)
            }
        }
    }

    private suspend fun extractColors(songId: Long) {
        val song = _songs.value.find { it.id == songId }
        if (song == null) {
            _artColors.value = ArtColors()
            return
        }
        runCatching {
            val request = ImageRequest.Builder(app)
                .data(song.artworkUri).size(Size(64, 64)).allowHardware(false).build()
            val result = app.imageLoader.execute(request)
            val bitmap = (result as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
            if (bitmap != null) {
                val palette = withContext(Dispatchers.IO) { Palette.from(bitmap).generate() }
                val a = palette.vibrantSwatch?.rgb ?: palette.dominantSwatch?.rgb
                val b = palette.darkVibrantSwatch?.rgb ?: palette.mutedSwatch?.rgb ?: a
                _artColors.value = ArtColors(
                    primary = a?.let { Color(it) } ?: Violet,
                    secondary = b?.let { Color(it) } ?: (a?.let { Color(it) } ?: Pink),
                )
            } else {
                _artColors.value = ArtColors()
            }
        }.onFailure { _artColors.value = ArtColors() }
    }

    fun hasAudioPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(app, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun rescan() {
        if (!hasAudioPermission()) {
            _libraryState.value = LibraryState.NoPermission
            return
        }
        scanJob?.cancel()
        _libraryState.value = LibraryState.Scanning
        scanJob = viewModelScope.launch {
            app.repository.scan(settings.sort.value).collect { update ->
                when (update) {
                    is ScanUpdate.Batch -> _songs.value = update.songs
                    is ScanUpdate.Done -> {
                        _songs.value = update.songs
                        _libraryState.value =
                            if (update.songs.isEmpty()) LibraryState.Empty else LibraryState.Ready
                    }
                    is ScanUpdate.Failed -> _libraryState.value = LibraryState.Error(update.messageFa)
                }
            }
        }
    }

    private fun snapshot() {
        val c = controller.value ?: return
        val md = c.mediaMetadata
        _playerUi.value = PlayerUi(
            mediaId = c.currentMediaItem?.mediaId,
            title = md.title?.toString() ?: "",
            artist = md.artist?.toString() ?: "",
            album = md.albumTitle?.toString() ?: "",
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.coerceAtLeast(0),
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            hasItems = c.mediaItemCount > 0,
        )
    }

    private fun Song.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri)
                    .build()
            )
            .build()

    fun playSongs(list: List<Song>, index: Int, shuffle: Boolean = false) {
        val c = controller.value ?: return
        if (list.isEmpty()) return
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(list.map { it.toMediaItem() }, index.coerceIn(0, list.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    fun shuffleAll() {
        val list = _songs.value
        if (list.isNotEmpty()) playSongs(list, list.indices.random(), shuffle = true)
    }

    fun playSong(song: Song) {
        val list = _songs.value
        val index = list.indexOfFirst { it.id == song.id }
        if (index >= 0) playSongs(list, index) else playSongs(listOf(song), 0)
    }

    /**
     * Immediately plays an audio file opened from another app (VIEW / SEND)
     * and asks the UI to open the Now Playing screen. Works even before the
     * library scan finishes and without library permission (the URI is granted).
     */
    fun playExternalUri(uri: Uri) {
        viewModelScope.launch {
            val c = controller.filterNotNull().first()
            val rawName = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cur -> if (cur.moveToFirst()) cur.getString(0) else null }
                }.getOrNull() ?: uri.lastPathSegment
            }
            val item = MediaItem.Builder()
                .setMediaId("ext:$uri")
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(ExternalPlayback.titleFromFileName(rawName))
                        .build()
                )
                .build()
            c.setMediaItem(item)
            c.prepare()
            c.play()
            _openPlayer.value = true
        }
    }

    /** Voice / assistant MEDIA_PLAY_FROM_SEARCH. Returns false when nothing matched. */
    suspend fun playFromSearch(query: String): Boolean {
        libraryState.first { it !is LibraryState.Scanning }
        val matches = ExternalPlayback.matchSongs(_songs.value, query)
        if (matches.isEmpty()) return false
        controller.filterNotNull().first()
        if (query.isBlank()) playSongs(matches, matches.indices.random(), shuffle = true)
        else playSongs(matches, 0)
        _openPlayer.value = true
        return true
    }

    fun togglePlayPause() {
        val c = controller.value ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.mediaItemCount == 0 && _songs.value.isNotEmpty()) {
                playSongs(_songs.value, 0)
            } else {
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
                c.play()
            }
        }
    }

    fun next() {
        controller.value?.let { if (it.hasNextMediaItem()) { it.seekToNextMediaItem(); it.prepare(); it.play() } }
    }

    fun previous() {
        controller.value?.let {
            if (it.currentPosition > 3000) it.seekTo(0)
            else if (it.hasPreviousMediaItem()) { it.seekToPreviousMediaItem(); it.prepare(); it.play() }
            else it.seekTo(0)
        }
    }

    fun seekTo(ms: Long) {
        controller.value?.seekTo(ms)
        _playerUi.value = _playerUi.value.copy(positionMs = ms)
    }

    fun setShuffle(enabled: Boolean) {
        controller.value?.shuffleModeEnabled = enabled
    }

    fun cycleRepeat() {
        val c = controller.value ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun recordSearch(q: String) {
        if (q.isNotBlank()) library.recordSearch(q)
    }

    fun songsOf(playlist: Playlist): List<Song> {
        val byId = _songs.value.associateBy { it.id }
        return playlist.songIds.mapNotNull { byId[it] }
    }

    fun favoriteSongs(): List<Song> {
        val fav = favorites.value
        return _songs.value.filter { it.id in fav }
    }

    fun startSleepTimer(minutes: Int) = SleepTimer.start(minutes) { controller.value }
    fun cancelSleepTimer() = SleepTimer.cancel()

    override fun onCleared() {
        listener?.let { listenedController?.removeListener(it) }
        super.onCleared()
    }
}