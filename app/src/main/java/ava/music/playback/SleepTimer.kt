package ava.music.playback

import androidx.media3.session.MediaController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Sleep timer with a gentle volume fade-out before pausing.
 * Lives in the app process, which stays alive while the foreground
 * playback service is running.
 */
object SleepTimer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    private val _remainingSec = MutableStateFlow<Long?>(null)
    val remainingSec: StateFlow<Long?> = _remainingSec

    /** "تا پایان آهنگ" mode: pause when the current track ends. */
    private val _endOfTrackActive = MutableStateFlow(false)
    val endOfTrackActive: StateFlow<Boolean> = _endOfTrackActive

    fun startEndOfTrack() {
        cancel()
        _endOfTrackActive.value = true
    }

    fun start(minutes: Int, controllerProvider: () -> MediaController?) {
        cancel()
        job = scope.launch {
            var remaining = minutes * 60L
            _remainingSec.value = remaining
            while (remaining > 0) {
                delay(1000)
                remaining--
                _remainingSec.value = remaining
            }
            // Fade out over ~4 seconds, then pause and restore volume.
            val controller = controllerProvider()
            if (controller != null) {
                val steps = 8
                for (i in steps downTo 0) {
                    controller.volume = i / steps.toFloat()
                    delay(450)
                }
                controller.pause()
                controller.volume = 1f
            }
            _remainingSec.value = null
            job = null
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _remainingSec.value = null
        _endOfTrackActive.value = false
    }
}