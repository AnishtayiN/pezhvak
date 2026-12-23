package ava.music.util

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import ava.music.data.Song

/**
 * Safe duplicate cleanup: NEVER deletes automatically. On Android 11+ the
 * system shows its own consent dialog (createDeleteRequest); below that the
 * caller must have asked the user first.
 */
object MediaDeleter {

    /** Android 11+: returns a system consent intent to launch, or null. */
    fun deleteRequest(context: Context, songs: List<Song>): PendingIntent? {
        if (Build.VERSION.SDK_INT < 30 || songs.isEmpty()) return null
        return runCatching {
            val uris = songs.map { it.contentUri }
            MediaStore.createDeleteRequest(context.contentResolver, uris)
        }.getOrNull()
    }

    /** Android 10 and below: direct delete. Returns number deleted. */
    fun deleteDirect(context: Context, songs: List<Song>): Int {
        var n = 0
        songs.forEach { song ->
            runCatching {
                n += context.contentResolver.delete(song.contentUri, null, null)
            }
        }
        return n
    }
}