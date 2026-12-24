package ava.music.util

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

/** Parses incoming VIEW / SEND / MEDIA_PLAY_FROM_SEARCH intents. */
object IncomingIntent {

    fun audioUri(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_VIEW ->
            intent.data?.takeIf { it.scheme == "content" || it.scheme == "file" }
        Intent.ACTION_SEND ->
            if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        else -> null
    }

    /** pezhvak://listen?c=CODE — scanned «listen together» QR link. */
    fun listenCode(intent: Intent): String? {
        val data = intent.data ?: return null
        if (intent.action != Intent.ACTION_VIEW || data.scheme != "pezhvak" || data.host != "listen") return null
        return data.getQueryParameter("c")?.takeIf { it.isNotBlank() }
    }

    fun isPlayFromSearch(intent: Intent): Boolean =
        intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH

    /** Best-effort query text from a play-from-search intent (voice assistants vary). */
    fun searchQuery(intent: Intent): String =
        intent.getStringExtra(SearchManager.QUERY)
            ?: intent.getStringExtra(MediaStore.EXTRA_MEDIA_TITLE)
            ?: intent.getStringExtra(MediaStore.EXTRA_MEDIA_ARTIST)
            ?: intent.getStringExtra(MediaStore.EXTRA_MEDIA_ALBUM)
            ?: intent.getStringExtra(MediaStore.EXTRA_MEDIA_GENRE)
            ?: ""
}