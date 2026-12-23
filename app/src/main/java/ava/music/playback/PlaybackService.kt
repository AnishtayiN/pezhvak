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
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import ava.music.App
import ava.music.MainActivity
import ava.music.R
import ava.music.data.Prefs
import ava.music.util.CrashReporter
import ava.music.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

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

    override fun onCreate() {
        super.onCreate()
        val app = application as App
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val sessionId = runCatching { audioManager.generateAudioSessionId() }.getOrDefault(C.AUDIO_SESSION_ID_UNSET)

        val exo = ExoPlayer.Builder(this)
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

        crossfade = CrossfadeEngine(this, exo).also {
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

        // React to settings changes live (crossfade, effects, speed/pitch, BT auto-start).
        scope.launch {
            app.settingsStore.extras.collect {
                crossfade?.fadeSec = app.settingsStore.extraInt(Prefs.CROSSFADE, 0)
                AudioEffects.apply(app.settingsStore)
                applySpeedPitch(exo, app)
                updateBtReceiver(app.settingsStore.extraBool(Prefs.BT_AUTO, false))
            }
        }
        updateBtReceiver(app.settingsStore.extraBool(Prefs.BT_AUTO, false))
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