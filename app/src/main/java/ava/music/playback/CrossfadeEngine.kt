package ava.music.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Soft crossfade between tracks: a secondary player starts the next track
 * [fadeSec] seconds early while the main player fades out, then the main
 * player advances and the secondary is released. The MediaSession always
 * stays bound to the main player, so notification/lock-screen/queue logic
 * is untouched. Any manual action cancels the fade instantly.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CrossfadeEngine(
    private val context: Context,
    private val main: ExoPlayer,
    private val renderersFactory: androidx.media3.exoplayer.RenderersFactory? = null,
) {

    var fadeSec: Int = 0
    private var secondary: ExoPlayer? = null
    private var fading = false
    private var completing = false
    private val handler = Handler(Looper.getMainLooper())
    private var rampRunnable: Runnable? = null

    private val tick = object : Runnable {
        override fun run() {
            check()
            handler.postDelayed(this, 250)
        }
    }

    fun start() { handler.post(tick) }
    fun stop() { handler.removeCallbacks(tick); cancel() }

    private fun check() {
        if (fadeSec <= 0 || !main.isPlaying || main.playbackState != Player.STATE_READY) return
        if (main.repeatMode == Player.REPEAT_MODE_ONE) return
        if (SleepTimer.remainingSec.value != null || SleepTimer.endOfTrackActive.value) return
        if (fading || !main.hasNextMediaItem()) return
        val dur = main.duration
        if (dur <= 0) return
        val remaining = dur - main.currentPosition
        if (remaining in 1..(fadeSec * 1000L)) beginFade()
    }

    private fun beginFade() {
        val nextIndex = main.nextMediaItemIndex
        if (nextIndex == androidx.media3.common.C.INDEX_UNSET) return
        val next = main.getMediaItemAt(nextIndex)
        fading = true
        val builder = ExoPlayer.Builder(context)
        renderersFactory?.let { builder.setRenderersFactory(it) }
        val sec = builder.build()
        secondary = sec
        sec.volume = 0f
        sec.setMediaItem(next)
        sec.prepare()
        sec.play()
        val steps = fadeSec * 4
        var i = 0
        val r = object : Runnable {
            override fun run() {
                i++
                val f = i.toFloat() / steps
                sec.volume = f.coerceIn(0f, 1f)
                main.volume = (1f - f).coerceIn(0f, 1f)
                if (i >= steps) {
                    completing = true
                    main.seekToNextMediaItem()
                    main.prepare()
                    main.play()
                    finish()
                } else handler.postDelayed(this, 250)
            }
        }
        rampRunnable = r
        handler.postDelayed(r, 250)
    }

    /** Called from the main player's onMediaItemTransition. */
    fun onTransition() {
        if (completing) { completing = false; finish() }
        else cancel()
    }

    fun cancel() {
        if (!fading && secondary == null) { main.volume = 1f; return }
        completing = false
        finish()
    }

    private fun finish() {
        rampRunnable?.let { handler.removeCallbacks(it) }
        rampRunnable = null
        fading = false
        main.volume = 1f
        secondary?.run { runCatching { release() } }
        secondary = null
    }
}