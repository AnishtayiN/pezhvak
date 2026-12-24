package ava.music.util

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persists the last fatal crash / playback error so the user can view and copy
 * a report inside the app instead of losing it silently.
 */
object CrashReporter {
    private const val FILE_NAME = "last_error_report.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(appContext, "CRASH", thread.name, throwable) }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    fun savePlaybackError(context: Context, detail: String, throwable: Throwable?) {
        runCatching { save(context.applicationContext, "PLAYBACK", "player", throwable, detail) }
    }

    private fun save(context: Context, kind: String, thread: String, t: Throwable?, extra: String? = null) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = buildString {
            appendLine("Pezhvak ${ava.music.BuildConfig.VERSION_NAME} — Error Report ($kind)")
            appendLine("Time: $time")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $thread")
            if (!extra.isNullOrBlank()) appendLine("Detail: $extra")
            if (t != null) {
                appendLine()
                appendLine(t.stackTraceToString())
            }
        }
        file(context).writeText(report)
    }

    fun read(context: Context): String? =
        runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
}