package ava.music.playback

import android.Manifest
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import ava.music.App
import ava.music.MainActivity
import ava.music.R
import ava.music.data.LrcParser
import ava.music.data.Lyrics
import ava.music.data.Prefs
import ava.music.data.Song
import ava.music.util.CrashReporter
import ava.music.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Background playback via Media3. MediaSessionService automatically promotes
 * itself to a foreground service with a media notification (incl. artwork and
 * lock-screen controls) while playing.
 *
 * v6: audio-session effects (EQ/bass/virtualizer/loudness), soft crossfade,
 * speed & pitch, live widget updates, optional Bluetooth auto-start.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var crossfade: CrossfadeEngine? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var btReceiver: BroadcastReceiver? = null
    private val vocalCut = VocalCutProcessor()

    // Metadata overlay bookkeeping (lock-screen lyrics line / private-song scrub).
    private var baseItem: MediaItem? = null
    private var lastSetMetadata: MediaMetadata? = null
    private var lyricForId: Long = -1
    private var lyricCache: Lyrics = Lyrics.EMPTY

    /** Adds the real-time vocal-cut processor to the audio chain (Sonic stays intact). */
    private inner class PezhvakRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): androidx.media3.exoplayer.audio.AudioSink =
            androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf<AudioProcessor>(vocalCut))
                .build()
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as App
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sessionId = runCatching { audioManager.generateAudioSessionId() }.getOrDefault(C.AUDIO_SESSION_ID_UNSET)

        val exo = ExoPlayer.Builder(this)
            .setRenderersFactory(PezhvakRenderersFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        if (sessionId != C.AUDIO_SESSION_ID_UNSET) {
            runCatching { exo.audioSessionId = sessionId }
            AudioEffects.attach(sessionId)
        }
        AudioEffects.apply(app.settingsStore)
        applySpeedPitch(exo, app)
        applyVocalCut(app)

        crossfade = CrossfadeEngine(this, exo, PezhvakRenderersFactory(this)).also {
            it.fadeSec = app.settingsStore.extraInt(Prefs.CROSSFADE, 0)
            it.start()
        }

        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                CrashReporter.savePlaybackError(
                    this@PlaybackService,
                    "خطای پخش: ${error.errorCodeName}",
                    error,
                )
                crossfade?.cancel()
                // Corrupted / unreadable file: skip to the next track if possible,
                // otherwise stop cleanly instead of crashing or looping on error.
                if (exo.hasNextMediaItem()) {
                    exo.seekToNextMediaItem()
                    exo.prepare()
                } else {
                    exo.pause()
                    android.widget.Toast.makeText(
                        this@PlaybackService,
                        "این فایل قابل پخش نیست؛ ممکن است خراب یا پشتیبانی‌نشده باشد.",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                WidgetUpdater.request(this@PlaybackService)
                if (player.playbackState == Player.STATE_ENDED && SleepTimer.endOfTrackActive.value) {
                    player.pause()
                    SleepTimer.cancel()
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                crossfade?.onTransition()
                baseItem = mediaItem
                lastSetMetadata = null
                lyricForId = -1
                lyricCache = Lyrics.EMPTY
                scope.launch {
                    skipPrivateIfNeeded(app)
                    refreshMetadataOverlay(app)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) crossfade?.cancel()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) crossfade?.cancel()
            }
        })

        val activityIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.notification_channel_name)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(notificationProvider)

        player = exo
        session = MediaSession.Builder(this, exo)
            .setSessionActivity(activityIntent)
            .setBitmapLoader(ArtworkBitmapLoader(this))
            .build()

        // React to settings changes live (crossfade, effects, speed/pitch, vocal cut, BT auto-start).
        scope.launch {
            app.settingsStore.extras.collect {
                crossfade?.fadeSec = app.settingsStore.extraInt(Prefs.CROSSFADE, 0)
                AudioEffects.apply(app.settingsStore)
                applySpeedPitch(exo, app)
                applyVocalCut(app)
                updateBtReceiver(app.settingsStore.extraBool(Prefs.BT_AUTO, false))
                refreshMetadataOverlay(app)
            }
        }
        // Re-lock / unlock private session: scrub or restore the notification metadata.
        scope.launch {
            app.lockStore.unlocked.collect {
                if (!it) skipPrivateIfNeeded(app)
                refreshMetadataOverlay(app)
            }
        }
        scope.launch {
            app.libraryStore.playlists.collect { refreshMetadataOverlay(app) }
        }
        // 1 Hz light ticker: keeps the current synced lyric line in the media
        // notification / lock screen while playing (only touches state on line change).
        scope.launch {
            while (true) {
                if (exo.isPlaying) refreshMetadataOverlay(app)
                app.lockStore.checkExpiry()
                delay(1000)
            }
        }
        updateBtReceiver(app.settingsStore.extraBool(Prefs.BT_AUTO, false))
    }

    private fun applyVocalCut(app: App) {
        vocalCut.enabled = app.settingsStore.extraBool(Prefs.VOCAL_CUT, false)
        vocalCut.strength = app.settingsStore.extraInt(Prefs.VOCAL_STRENGTH, 85) / 100f
    }

    /**
     * Notification / lock-screen metadata overlay:
     * - private song while the session is locked → generic «آهنگ خصوصی» (no leaks)
     * - otherwise, if enabled, the artist line carries the current synced lyric line
     * The in-app UI reads titles/artists from the library, so it is unaffected.
     */
    private suspend fun refreshMetadataOverlay(app: App) {
        val exo = player ?: return
        val current = exo.currentMediaItem ?: return
        // If the item changed outside our overlay (cover/tag edit, new track),
        // adopt it as the new base.
        if (current.mediaMetadata != lastSetMetadata || baseItem?.mediaId != current.mediaId) {
            baseItem = current
            lastSetMetadata = null
        }
        val base = baseItem ?: current
        val id = current.mediaId.toLongOrNull()
        val lockedIds =
            if (app.lockStore.unlocked.value) emptySet()
            else app.libraryStore.playlists.value.filter { it.locked }.flatMap { it.songIds }.toSet()
        val private = id != null && id in lockedIds

        var desired: MediaMetadata = base.mediaMetadata
        if (private) {
            desired = MediaMetadata.Builder()
                .setTitle("آهنگ خصوصی")
                .setArtist("پژواک")
                .build()
        } else if (id != null && app.settingsStore.extraBool(Prefs.LYRIC_NOTIF, true)) {
            if (lyricForId != id) {
                lyricForId = id
                lyricCache = withContext(Dispatchers.IO) {
                    runCatching {
                        val path = app.repository.pathOf(id)
                        app.lyricsStore.load(
                            Song(id, base.mediaMetadata.title?.toString() ?: "", base.mediaMetadata.artist?.toString() ?: "", "", 0, exo.duration.coerceAtLeast(0), 0, path)
                        )
                    }.getOrDefault(Lyrics.EMPTY)
                }
            }
            if (lyricCache.synced) {
                val idx = LrcParser.activeIndex(lyricCache, exo.currentPosition.coerceAtLeast(0))
                val line = lyricCache.lines.getOrNull(idx)?.text?.takeIf { it.isNotBlank() }
                if (line != null) {
                    desired = base.mediaMetadata.buildUpon().setArtist(line).build()
                }
            }
        }

        val wanted = base.buildUpon().setMediaMetadata(desired).build()
        if (wanted.mediaMetadata != exo.currentMediaItem?.mediaMetadata) {
            runCatching { exo.replaceMediaItem(exo.currentMediaItemIndex, wanted) }
            lastSetMetadata = desired
        }
    }

    /** Private tracks never auto-play while the session is locked: skip ahead or pause. */
    private fun skipPrivateIfNeeded(app: App) {
        val exo = player ?: return
        if (app.lockStore.unlocked.value) return
        val lockedIds = app.libraryStore.playlists.value.filter { it.locked }.flatMap { it.songIds }.toSet()
        if (lockedIds.isEmpty()) return
        val id = exo.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        if (id !in lockedIds) return
        var i = exo.currentMediaItemIndex + 1
        while (i < exo.mediaItemCount && exo.getMediaItemAt(i).mediaId.toLongOrNull() in lockedIds) i++
        if (i < exo.mediaItemCount) {
            exo.seekTo(i, 0)
            exo.prepare()
        } else {
            exo.pause()
        }
    }

    private fun applySpeedPitch(exo: ExoPlayer, app: App) {
        val speed = app.settingsStore.extraFloat(Prefs.SPEED, 1f).coerceIn(0.5f, 2f)
        val pitch = app.settingsStore.extraFloat(Prefs.PITCH, 1f).coerceIn(0.5f, 2f)
        runCatching { exo.playbackParameters = PlaybackParameters(speed, pitch) }
    }

    /** Optional: start playback when a Bluetooth audio device connects. */
    private fun updateBtReceiver(enabled: Boolean) {
        if (!enabled) {
            btReceiver?.let { runCatching { unregisterReceiver(it) } }
            btReceiver = null
            return
        }
        if (btReceiver != null) return
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED) return
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, -1)
                if (state != BluetoothAdapter.STATE_CONNECTED) return
                val p = player ?: return
                if (!p.isPlaying && p.mediaItemCount > 0) {
                    if (p.playbackState == Player.STATE_ENDED) p.seekTo(0, 0)
                    p.play()
                }
            }
        }
        runCatching {
            registerReceiver(receiver, IntentFilter(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED))
            btReceiver = receiver
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 ||
            p.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        crossfade?.stop()
        crossfade = null
        btReceiver?.let { runCatching { unregisterReceiver(it) } }
        btReceiver = null
        AudioEffects.release()
        session?.run {
            release()
            session = null
        }
        player?.run {
            release()
            player = null
        }
        super.onDestroy()
    }
}