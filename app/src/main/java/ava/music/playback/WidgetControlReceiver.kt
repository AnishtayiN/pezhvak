package ava.music.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import ava.music.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Control endpoint for home-screen widgets and the Quick Settings tile.
 * Works even when the UI is gone: waits briefly for the MediaController.
 */
class WidgetControlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as App
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val controller = withTimeoutOrNull(4000) {
                    app.playerConnection.controller.filterNotNull().first()
                } ?: return@launch
                when (action) {
                    ACTION_TOGGLE -> {
                        if (controller.isPlaying) controller.pause()
                        else {
                            if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
                            if (controller.playbackState == Player.STATE_ENDED) controller.seekTo(0, 0)
                            controller.play()
                        }
                    }
                    ACTION_NEXT -> if (controller.hasNextMediaItem()) {
                        controller.seekToNextMediaItem(); controller.prepare(); controller.play()
                    }
                    ACTION_PREV -> {
                        if (controller.currentPosition > 3000) controller.seekTo(0)
                        else if (controller.hasPreviousMediaItem()) {
                            controller.seekToPreviousMediaItem(); controller.prepare(); controller.play()
                        } else controller.seekTo(0)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "ava.music.widget.TOGGLE"
        const val ACTION_NEXT = "ava.music.widget.NEXT"
        const val ACTION_PREV = "ava.music.widget.PREV"
    }
}