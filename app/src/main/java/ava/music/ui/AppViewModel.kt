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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import ava.music.App
import ava.music.data.ExternalPlayback
import ava.music.data.LockStore
import ava.music.data.Lyrics
import ava.music.data.OnlineLyrics
import ava.music.data.Playlist
import ava.music.data.Prefs
import ava.music.data.ScanUpdate
import ava.music.data.SmartShuffle
import ava.music.data.Song
import ava.music.data.SongSort
import ava.music.data.SortOrder
import ava.music.data.TagStore
import ava.music.data.ThemeSpec
import ava.music.net.ListenSession
import ava.music.playback.SleepTimer
import ava.music.ui.theme.Pink
import ava.music.ui.theme.Violet
import ava.music.util.ShakeDetector
import ava.music.util.UpdateChecker
import ava.music.util.WaveformCache
import ava.music.widget.WidgetUpdater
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

/** One entry of the live play queue. */
data class QueueEntry(val index: Int, val mediaId: String, val title: String, val artist: String, val durationMs: Long)

data class ArtistGroup(val name: String, val count: Int)
data class AlbumGroup(val albumId: Long, val name: String, val artist: String, val count: Int)
data class FolderGroup(val path: String, val count: Int)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    val settings = app.settingsStore
    val library = app.libraryStore
    val covers = app.coverStore
    val lyricsStore = app.lyricsStore
    val stats = app.statsStore
    val tags = app.tagStore
    val themes = app.themeStore
    val lock = app.lockStore
    val favorites = library.favorites
    val playlists = library.playlists
    val recentSearches = library.recentSearches
    val controller = app.playerConnection.controller

    private val _songs = MutableStateFlow<List<Song>>(emptyList())

    /** Song ids hidden right now (locked playlists while the private session is locked). */
    val lockedSongIds: StateFlow<Set<Long>> =
        combine(playlists, lock.unlocked) { lists, unlocked ->
            if (unlocked) emptySet() else lists.filter { it.locked }.flatMap { it.songIds }.toSet()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** The library as the UI may see it — private songs never leak while locked. */
    val songs: StateFlow<List<Song>> =
        combine(_songs, lockedSongIds) { all, hidden ->
            if (hidden.isEmpty()) all else all.filterNot { it.id in hidden }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Active theme (preset or custom), reacting instantly to changes. */
    val themeSpec: StateFlow<ThemeSpec> =
        combine(settings.extras, themes.custom) { extras, custom ->
            val id = extras[Prefs.THEME_ID] ?: "pezhvak"
            ThemeSpec.preset(id) ?: custom.find { it.id == id } ?: ThemeSpec.PEZHVAK
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeSpec.PEZHVAK)

    fun applyTheme(id: String) {
        settings.setExtra(Prefs.THEME_ID, id)
        val spec = themes.resolve(id)
        settings.setExtra(Prefs.VIS_STYLE, spec.visStyle.toString())
    }

    private val _libraryState = MutableStateFlow<LibraryState>(LibraryState.Scanning)
    val libraryState: StateFlow<LibraryState> = _libraryState

    private val _playerUi = MutableStateFlow(PlayerUi())
    val playerUi: StateFlow<PlayerUi> = _playerUi

    private val _artColors = MutableStateFlow(ArtColors())

    /** Cover colors, blended with the theme — or fixed to the theme when blending is off. */
    val artColors: StateFlow<ArtColors> =
        combine(_artColors, themeSpec) { art, spec ->
            if (spec.coverBlend) art
            else ArtColors(Color(spec.primary), Color(spec.accent))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ArtColors())

    // ---- In-app updates ----
    private val _updateInfo = MutableStateFlow<UpdateChecker.UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateChecker.UpdateInfo?> = _updateInfo
    private val _updateProgress = MutableStateFlow<Int?>(null)
    val updateProgress: StateFlow<Int?> = _updateProgress
    private var updateJob: Job? = null

    // ---- Waveform seek ----
    private val _waveform = MutableStateFlow<FloatArray?>(null)
    val waveform: StateFlow<FloatArray?> = _waveform
    private var waveformJob: Job? = null

    val sleepRemaining = SleepTimer.remainingSec
    val sleepEndOfTrack = SleepTimer.endOfTrackActive

    /** Bumped whenever a custom cover changes, so artwork reloads everywhere. */
    private val _coverRev = MutableStateFlow(0)
    val coverRev: StateFlow<Int> = _coverRev

    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue: StateFlow<List<QueueEntry>> = _queue

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    val searchResults: StateFlow<List<Song>> =
        combine(songs, _searchQuery) { songs, q ->
            if (q.trim().isEmpty()) emptyList()
            else ExternalPlayback.matchSongs(songs, q).take(300)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSongs: StateFlow<List<Song>> =
        combine(songs, library.recentPlayed) { songs, ids ->
            val byId = songs.associateBy { it.id }
            ids.mapNotNull { byId[it] }.take(12)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Most frequent artists in the library — used as trending search chips. */
    val trendingArtists: StateFlow<List<String>> =
        songs.map { songs ->
            songs.groupingBy { it.artist }.eachCount().entries
                .filter { it.key != "خواننده ناشناس" }
                .sortedByDescending { it.value }
                .take(6)
                .map { it.key }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistGroup>> =
        songs.map { songs ->
            songs.groupingBy { it.artist }.eachCount().entries
                .sortedBy { it.key }
                .map { ArtistGroup(it.key, it.value) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<AlbumGroup>> =
        songs.map { songs ->
            songs.groupBy { it.albumId }.values
                .map { AlbumGroup(it[0].albumId, it[0].album, it[0].artist, it.size) }
                .sortedBy { it.name }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderGroup>> =
        songs.map { songs ->
            songs.filter { it.path.isNotEmpty() }
                .groupingBy { it.path.substringBeforeLast('/', "/") }
                .eachCount().entries
                .sortedBy { it.key }
                .map { FolderGroup(it.key, it.value) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    fun notify(msg: String) { _message.value = msg }
    fun consumeMessage() { _message.value = null }

    /** Set when an external file / voice search starts playback and the player should open. */
    private val _openPlayer = MutableStateFlow(false)
    val openPlayer: StateFlow<Boolean> = _openPlayer
    fun consumeOpenPlayer() { _openPlayer.value = false }

    /** Pending «listen together» join code from a scanned QR link. */
    private val _pendingListenCode = MutableStateFlow<String?>(null)
    val pendingListenCode: StateFlow<String?> = _pendingListenCode
    fun setPendingListenCode(code: String) { _pendingListenCode.value = code }
    fun consumePendingListenCode() { _pendingListenCode.value = null }

    private var scanJob: Job? = null
    private var listener: Player.Listener? = null
    private var listenedController: Player? = null
    private var shakeDetector: ShakeDetector? = null

    // Stats bookkeeping
    private var lastTrackId: Long? = null
    private var lastTrackListenedMs = 0L
    private var halfSecondTicks = 0

    /** Current song as the UI may see it (null when private + locked → generic UI). */
    val currentSong: Song?
        get() {
            val id = _playerUi.value.mediaId?.toLongOrNull() ?: return null
            if (id in lockedSongIds.value) return null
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
            tags.overrides.collect {
                if (_songs.value.isNotEmpty()) _songs.value = tags.apply(_songs.value)
            }
        }
        viewModelScope.launch {
            settings.extras.collect {
                val shakeOn = settings.extraBool(Prefs.SHAKE, false)
                if (shakeOn) {
                    if (shakeDetector == null) {
                        shakeDetector = ShakeDetector(app) {
                            shuffleAll()
                            notify("پخش تصادفی با تکان گوشی!")
                        }
                    }
                    shakeDetector?.start()
                } else shakeDetector?.stop()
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
                            snapshotQueue()
                        }
                    }
                    c.addListener(l)
                    listener = l
                    listenedController = c
                    snapshot()
                    snapshotQueue()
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
                    lastTrackListenedMs += 500
                    halfSecondTicks++
                    if (halfSecondTicks >= 2) {
                        halfSecondTicks = 0
                        stats.addListenSeconds(1)
                    }
                }
                delay(500)
            }
        }
        // On track change: history, play counts, artwork colors app-wide.
        viewModelScope.launch {
            _playerUi.map { it.mediaId }.distinctUntilChanged().collect { mediaId ->
                val id = mediaId?.toLongOrNull()
                val prev = lastTrackId
                if (prev != null && lastTrackListenedMs > 15_000) stats.recordPlay(prev)
                lastTrackId = id
                lastTrackListenedMs = 0
                if (id == null) {
                    if (mediaId != null) _artColors.value = ArtColors()
                    return@collect
                }
                library.recordPlayed(id)
                extractColors(id)
                loadWaveform(id)
            }
        }
        // Auto update check: once a day, silent, only when enabled.
        viewModelScope.launch {
            delay(6000)
            checkUpdate(force = false)
        }
    }

    private fun loadWaveform(songId: Long) {
        waveformJob?.cancel()
        _waveform.value = WaveformCache.load(app, songId)
        if (_waveform.value != null) return
        waveformJob = viewModelScope.launch {
            val song = _songs.value.find { it.id == songId } ?: return@launch
            val peaks = WaveformCache.compute(app, song)
            if (peaks != null && _playerUi.value.mediaId == songId.toString()) {
                _waveform.value = peaks
            }
        }
    }

    // ---- In-app updates ----

    /** Checks GitHub releases. [force] = manual check from Settings (ignores daily throttle). */
    fun checkUpdate(force: Boolean) {
        if (!force && !settings.extraBool(Prefs.UPDATE_CHECK, true)) return
        val last = settings.extra(Prefs.UPDATE_LAST, "0").toLongOrNull() ?: 0L
        if (!force && System.currentTimeMillis() - last < 24 * 3600 * 1000L) return
        viewModelScope.launch {
            val info = UpdateChecker.check()
            if (info != null) {
                settings.setExtra(Prefs.UPDATE_LAST, System.currentTimeMillis().toString())
                if (info.version != settings.extra(Prefs.UPDATE_SKIP, "")) {
                    _updateInfo.value = info
                } else if (force) notify("نسخه ${info.version} نادیده گرفته شده است")
            } else if (force) {
                notify("نسخه جدیدی نیست؛ شما به‌روز هستید")
            }
        }
    }

    fun dismissUpdate() { _updateInfo.value = null }

    fun skipUpdateVersion() {
        _updateInfo.value?.let { settings.setExtra(Prefs.UPDATE_SKIP, it.version) }
        _updateInfo.value = null
    }

    fun downloadAndInstallUpdate() {
        val info = _updateInfo.value ?: return
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            _updateProgress.value = 0
            val file = UpdateChecker.download(app, info) { pct -> _updateProgress.value = pct }
            _updateProgress.value = null
            if (file == null) {
                notify("دانلود ممکن نشد؛ اتصال اینترنت را بررسی کنید")
                return@launch
            }
            if (!UpdateChecker.canInstall(app)) {
                _pendingInstall.value = file
                return@launch
            }
            if (UpdateChecker.install(app, file)) {
                _updateInfo.value = null
            } else notify("باز کردن نصب‌کننده ممکن نشد")
        }
    }

    private val _pendingInstall = MutableStateFlow<java.io.File?>(null)
    val pendingInstall: StateFlow<java.io.File?> = _pendingInstall

    fun retryInstall() {
        val file = _pendingInstall.value ?: return
        if (UpdateChecker.canInstall(app)) {
            _pendingInstall.value = null
            if (UpdateChecker.install(app, file)) _updateInfo.value = null
        } else {
            UpdateChecker.openInstallPermission(app)
        }
    }

    fun cancelPendingInstall() { _pendingInstall.value = null }

    private suspend fun extractColors(songId: Long) {
        val song = _songs.value.find { it.id == songId }
        if (song == null) {
            _artColors.value = ArtColors()
            return
        }
        runCatching {
            val request = ImageRequest.Builder(app)
                .data(covers.effectiveArtwork(song)).size(Size(64, 64)).allowHardware(false).build()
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
                    is ScanUpdate.Batch -> _songs.value = tags.apply(update.songs)
                    is ScanUpdate.Done -> {
                        _songs.value = tags.apply(update.songs)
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

    private fun snapshotQueue() {
        val c = controller.value ?: return
        val entries = ArrayList<QueueEntry>(c.mediaItemCount.coerceAtMost(500))
        val timeline = c.currentTimeline
        val window = androidx.media3.common.Timeline.Window()
        val byId = _songs.value.associateBy { it.id }
        val hidden = lockedSongIds.value
        for (i in 0 until c.mediaItemCount.coerceAtMost(500)) {
            val item = c.getMediaItemAt(i)
            val dur = if (!timeline.isEmpty) timeline.getWindow(i, window).durationMs else 0
            // Library metadata wins over player metadata (which may carry the
            // current lyric line for the lock screen, or a privacy scrub).
            val lib = item.mediaId.toLongOrNull()?.let { byId[it] }
            val priv = lib != null && lib.id in hidden
            entries.add(
                QueueEntry(
                    index = i,
                    mediaId = item.mediaId,
                    title = if (priv) "آهنگ خصوصی" else lib?.title ?: item.mediaMetadata.title?.toString() ?: "آهنگ",
                    artist = if (priv) "" else lib?.artist ?: item.mediaMetadata.artist?.toString() ?: "",
                    durationMs = if (dur > 0) dur else 0,
                )
            )
        }
        _queue.value = entries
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
                    .setArtworkUri(covers.effectiveArtwork(this))
                    .build()
            )
            .build()

    fun playSongs(list: List<Song>, index: Int, shuffle: Boolean = false) {
        val c = controller.value ?: return
        val hidden = lockedSongIds.value
        val visible = if (hidden.isEmpty()) list else list.filterNot { it.id in hidden }
        if (visible.isEmpty()) return
        val startId = list.getOrNull(index)?.id
        val startIndex = visible.indexOfFirst { it.id == startId }.coerceAtLeast(0)
        if (shuffle && settings.extraBool(Prefs.SMART_SHUFFLE, true)) {
            // Smart shuffle: pre-ordered random queue (no same artist back-to-back,
            // recently played pushed later); ExoPlayer shuffle stays off.
            val ordered = SmartShuffle.order(visible, library.recentPlayed.value)
            c.shuffleModeEnabled = false
            c.setMediaItems(ordered.map { it.toMediaItem() }, 0, 0L)
        } else {
            c.shuffleModeEnabled = shuffle
            c.setMediaItems(visible.map { it.toMediaItem()}, startIndex.coerceIn(0, visible.lastIndex), 0L)
        }
        c.prepare()
        c.play()
    }

    fun shuffleAll() {
        val list = songs.value
        if (list.isNotEmpty()) playSongs(list, 0, shuffle = true)
    }

    fun playSong(song: Song) {
        val list = songs.value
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
        val matches = ExternalPlayback.matchSongs(songs.value, query)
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
            if (c.mediaItemCount == 0 && songs.value.isNotEmpty()) {
                playSongs(songs.value, 0)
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

    // ---- Speed & pitch (Sonic keeps pitch natural when only speed changes) ----

    /** Slowed presets: key → (speed, pitch). Pure mapping, unit-testable. */
    object SlowPresets {
        val ALL = linkedMapOf(
            "normal" to (1.00f to 1.00f),
            "slow_reverb" to (0.85f to 0.85f),
            "heavy" to (0.80f to 0.80f),
        )
        fun labelFa(key: String): String = when (key) {
            "normal" -> "عادی"
            "slow_reverb" -> "اسلو و ریورب"
            "heavy" -> "اسلو سنگین"
            else -> "دستی"
        }
        fun activeKey(speed: Float, pitch: Float): String =
            ALL.entries.find {
                kotlin.math.abs(it.value.first - speed) < 0.005f && kotlin.math.abs(it.value.second - pitch) < 0.005f
            }?.key ?: "custom"
    }

    fun applySlowPreset(key: String) {
        val (speed, pitch) = SlowPresets.ALL[key] ?: return
        settings.setExtra(Prefs.SPEED, speed.toString())
        settings.setExtra(Prefs.PITCH, pitch.toString())
        settings.setExtra(Prefs.SLOW_PRESET, key)
        // a touch of space for the reverb preset
        if (key == "slow_reverb" && settings.extraInt(Prefs.VIRTUALIZER, 0) == 0) {
            settings.setExtra(Prefs.VIRTUALIZER, "350")
        }
        applyPlaybackParams()
    }

    fun setSpeed(v: Float) {
        settings.setExtra(Prefs.SPEED, v.coerceIn(0.5f, 2f).toString())
        settings.setExtra(Prefs.SLOW_PRESET, SlowPresets.activeKey(v.coerceIn(0.5f, 2f), settings.extraFloat(Prefs.PITCH, 1f)))
        applyPlaybackParams()
    }

    fun setPitch(v: Float) {
        settings.setExtra(Prefs.PITCH, v.coerceIn(0.5f, 2f).toString())
        settings.setExtra(Prefs.SLOW_PRESET, SlowPresets.activeKey(settings.extraFloat(Prefs.SPEED, 1f), v.coerceIn(0.5f, 2f)))
        applyPlaybackParams()
    }

    private fun applyPlaybackParams() {
        val speed = settings.extraFloat(Prefs.SPEED, 1f)
        val pitch = settings.extraFloat(Prefs.PITCH, 1f)
        runCatching { controller.value?.playbackParameters = PlaybackParameters(speed, pitch) }
    }

    // ---- Queue ----

    fun playQueueIndex(index: Int) {
        val c = controller.value ?: return
        val id = runCatching { c.getMediaItemAt(index).mediaId.toLongOrNull() }.getOrNull()
        if (id != null && id in lockedSongIds.value) {
            notify("این آهنگ در فهرست خصوصی قفل است")
            return
        }
        c.seekTo(index, 0); c.prepare(); c.play()
    }

    fun moveQueueItem(from: Int, to: Int) {
        val c = controller.value ?: return
        if (from == to || from < 0 || to < 0 || from >= c.mediaItemCount || to >= c.mediaItemCount) return
        runCatching { c.moveMediaItem(from, to) }
    }

    fun removeFromQueue(index: Int) {
        val c = controller.value ?: return
        if (index < 0 || index >= c.mediaItemCount) return
        runCatching { c.removeMediaItem(index) }
    }

    fun playNext(song: Song) {
        val c = controller.value ?: return
        if (c.mediaItemCount == 0) { playSongs(listOf(song), 0); return }
        runCatching { c.addMediaItem(c.currentMediaItemIndex + 1, song.toMediaItem()) }
        notify("پخش بعدی: ${song.title}")
    }

    fun addToQueue(song: Song) {
        val c = controller.value ?: return
        if (c.mediaItemCount == 0) { playSongs(listOf(song), 0); return }
        runCatching { c.addMediaItem(song.toMediaItem()) }
        notify("به صف پخش اضافه شد")
    }

    // ---- Custom covers ----

    fun onSongCoverChanged(songId: Long) {
        _coverRev.value++
        val current = currentSong
        if (current?.id == songId) {
            controller.value?.let { c ->
                runCatching { c.replaceMediaItem(c.currentMediaItemIndex, current.toMediaItem()) }
            }
            viewModelScope.launch { extractColors(songId) }
        }
        WidgetUpdater.request(app, force = true)
    }

    fun onPlaylistCoverChanged() { _coverRev.value++ }

    // ---- Tags (in-app only) ----

    fun saveTags(songId: Long, title: String, artist: String, album: String) {
        tags.set(songId, TagStore.Tags(title.trim(), artist.trim(), album.trim()))
        _songs.value = tags.apply(_songs.value)
        val current = currentSong
        if (current?.id == songId) {
            controller.value?.let { c ->
                runCatching { c.replaceMediaItem(c.currentMediaItemIndex, current.toMediaItem()) }
            }
        }
        notify("اطلاعات آهنگ ذخیره شد")
    }

    // ---- Lyrics (local first; manual always wins; LRCLIB when enabled) ----

    suspend fun loadLyrics(song: Song): Lyrics = withContext(Dispatchers.IO) {
        val local = lyricsStore.load(song)
        if (local.lines.isNotEmpty()) return@withContext local
        if (!settings.extraBool(Prefs.LYRICS_ONLINE, true)) return@withContext local
        if (lyricsStore.hasOnlineMiss(song.id)) return@withContext local
        fetchOnline(song) ?: local
    }

    /** Manual online retry (ignores the not-found marker). */
    suspend fun retryOnlineLyrics(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        lyricsStore.clearOnlineMiss(song.id)
        fetchOnline(song)
    }

    private fun fetchOnline(song: Song): Lyrics? {
        val l = OnlineLyrics.fetch(song.title, song.artist, song.durationMs)
        if (l != null && l.lines.isNotEmpty()) lyricsStore.saveOnline(song.id, l)
        else lyricsStore.markOnlineMiss(song.id)
        return l
    }

    fun saveUserLyrics(songId: Long, raw: String) {
        lyricsStore.saveUser(songId, raw)
        notify("متن آهنگ ذخیره شد")
    }

    // ---- Search / playlists helpers ----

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
        return songs.value.filter { it.id in fav }
    }

    fun songsOfArtist(name: String): List<Song> = songs.value.filter { it.artist == name }
    fun songsOfAlbum(albumId: Long): List<Song> = songs.value.filter { it.albumId == albumId }
    fun songsOfFolder(path: String): List<Song> =
        songs.value.filter { it.path.isNotEmpty() && it.path.substringBeforeLast('/', "/") == path }

    // ---- Sleep timer ----

    fun startSleepTimer(minutes: Int) = SleepTimer.start(minutes) { controller.value }
    fun startSleepEndOfTrack() = SleepTimer.startEndOfTrack()
    fun cancelSleepTimer() = SleepTimer.cancel()

    // ---- Vocal removal (real-time center cut) ----

    fun setVocalCut(enabled: Boolean) {
        settings.setExtra(Prefs.VOCAL_CUT, if (enabled) "1" else "0")
    }

    fun setVocalStrength(percent: Int) {
        settings.setExtra(Prefs.VOCAL_STRENGTH, percent.coerceIn(0, 100).toString())
    }

    /** Optional offline karaoke copy saved to Music/Pezhvak; original untouched. */
    fun saveKaraokeCopy(song: Song) {
        viewModelScope.launch {
            notify("در حال ساخت نسخه کارائوکه…")
            val strength = settings.extraInt(Prefs.VOCAL_STRENGTH, 85) / 100f
            val uri = withContext(Dispatchers.IO) {
                ava.music.util.AudioProcessing.saveKaraokeCopy(app, song, strength)
            }
            notify(if (uri != null) "نسخه کارائوکه در Music/Pezhvak ذخیره شد" else "ساخت نسخه کارائوکه ممکن نشد")
            if (uri != null) rescan()
        }
    }

    // ---- Private playlists ----

    fun setPlaylistLocked(id: Long, locked: Boolean) {
        library.setLocked(id, locked)
        if (locked) lock.lock()
    }

    fun lockAllPlaylists() {
        library.lockAll()
        lock.lock()
        notify("همه فهرست‌ها قفل شدند")
    }

    // ---- Listen together (local Wi-Fi) ----

    val listenState = ListenSession.state

    fun startListenHost(): Boolean = ListenSession.startHost(app)

    fun joinListen(code: String): Boolean = ListenSession.join(app, code) { songs.value }

    fun stopListen() {
        ListenSession.stop()
    }

    fun resyncListen() = ListenSession.resync()

    override fun onCleared() {
        shakeDetector?.stop()
        listener?.let { listenedController?.removeListener(it) }
        super.onCleared()
    }
}