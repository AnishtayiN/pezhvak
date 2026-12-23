package ava.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.palette.graphics.Palette
import ava.music.MainActivity
import ava.music.R
import ava.music.data.CoverStore
import ava.music.playback.WidgetControlReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Live glass widgets, tinted by the current artwork. Updates are throttled
 * (max 1/s) and skipped entirely when no widget is installed — zero cost otherwise.
 */
object WidgetUpdater {
    private var lastUpdate = 0L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun request(context: Context, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastUpdate < 1000) return
        lastUpdate = now
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("pezhvak_widgets", Context.MODE_PRIVATE)
        val smallIds = decodeIds(prefs.getString("small_ids", null))
        val mediumIds = decodeIds(prefs.getString("medium_ids", null))
        if (smallIds.isEmpty() && mediumIds.isEmpty()) return
        val app = appContext as ava.music.App
        scope.launch {
            val controller = app.playerConnection.controller.value
            val item = controller?.currentMediaItem
            val title = item?.mediaMetadata?.title?.toString() ?: "پژواک"
            val artist = item?.mediaMetadata?.artist?.toString() ?: "پخش‌کننده موسیقی"
            val playing = controller?.isPlaying == true
            val artworkUri = item?.mediaMetadata?.artworkUri
            val bmp: Bitmap? = artworkUri?.let { uri ->
                withContext(Dispatchers.IO) { CoverStore.decodeSafe(appContext, uri, 160) }
            }
            val accent: Int = bmp?.let {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val p = Palette.from(it).generate()
                        p.vibrantSwatch?.rgb ?: p.dominantSwatch?.rgb
                    }.getOrNull()
                }
            } ?: Color.parseColor("#8B5CF6")
            val manager = AppWidgetManager.getInstance(appContext)
            if (smallIds.isNotEmpty()) {
                manager.updateAppWidget(smallIds.toIntArray(), build(appContext, R.layout.widget_small, title, artist, playing, bmp, accent, false))
            }
            if (mediumIds.isNotEmpty()) {
                manager.updateAppWidget(mediumIds.toIntArray(), build(appContext, R.layout.widget_medium, title, artist, playing, bmp, accent, true))
            }
        }
    }

    private fun build(
        context: Context, layout: Int, title: String, artist: String,
        playing: Boolean, bmp: Bitmap?, accent: Int, withPrev: Boolean,
    ): RemoteViews = RemoteViews(context.packageName, layout).apply {
        setTextViewText(R.id.w_title, title)
        setTextViewText(R.id.w_artist, artist)
        if (bmp != null) setImageViewBitmap(R.id.w_art, bmp)
        else setImageViewResource(R.id.w_art, R.drawable.artwork_placeholder)
        setImageViewResource(R.id.w_play, if (playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        setInt(R.id.w_accent, "setBackgroundColor", accent)
        setOnClickPendingIntent(R.id.w_play, controlIntent(context, WidgetControlReceiver.ACTION_TOGGLE, 1))
        setOnClickPendingIntent(R.id.w_next, controlIntent(context, WidgetControlReceiver.ACTION_NEXT, 2))
        if (withPrev) setOnClickPendingIntent(R.id.w_prev, controlIntent(context, WidgetControlReceiver.ACTION_PREV, 3))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setOnClickPendingIntent(R.id.w_root, open)
    }

    private fun controlIntent(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, WidgetControlReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun saveIds(context: Context, key: String, ids: IntArray) {
        context.getSharedPreferences("pezhvak_widgets", Context.MODE_PRIVATE)
            .edit().putString(key, ids.joinToString(",")).apply()
    }

    fun removeIds(context: Context, key: String, ids: IntArray) {
        val prefs = context.getSharedPreferences("pezhvak_widgets", Context.MODE_PRIVATE)
        val current = decodeIds(prefs.getString(key, null)).toMutableList()
        current.removeAll(ids.toSet())
        prefs.edit().putString(key, current.joinToString(",")).apply()
    }

    private fun decodeIds(raw: String?): List<Int> =
        raw?.split(',')?.mapNotNull { it.toIntOrNull() } ?: emptyList()
}

/** Small widget: artwork + title + play/next (2×1). */
class PezhvakWidgetSmall : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.saveIds(context, "small_ids", ids)
        WidgetUpdater.request(context, force = true)
    }
    override fun onDeleted(context: Context, ids: IntArray) { WidgetUpdater.removeIds(context, "small_ids", ids) }
    override fun onDisabled(context: Context) { WidgetUpdater.saveIds(context, "small_ids", IntArray(0)) }
}

/** Medium widget: artwork + title + prev/play/next + accent bar (4×2). */
class PezhvakWidgetMedium : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetUpdater.saveIds(context, "medium_ids", ids)
        WidgetUpdater.request(context, force = true)
    }
    override fun onDeleted(context: Context, ids: IntArray) { WidgetUpdater.removeIds(context, "medium_ids", ids) }
    override fun onDisabled(context: Context) { WidgetUpdater.saveIds(context, "medium_ids", IntArray(0)) }
}