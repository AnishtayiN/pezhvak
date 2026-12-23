package ava.music.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** App-wide connection to the playback service. */
class PlayerConnection(context: Context) {
    private val appContext = context.applicationContext
    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller

    init {
        connect()
    }

    private fun connect() {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                runCatching { _controller.value = future.get() }
                    .onFailure { scheduleReconnect() }
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun scheduleReconnect() {
        android.os.Handler(appContext.mainLooper).postDelayed({
            if (_controller.value == null) connect()
        }, 1500)
    }
}