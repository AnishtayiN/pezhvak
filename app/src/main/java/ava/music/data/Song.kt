package ava.music.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val dateAdded: Long,
    /** File path from MediaStore (for .lrc sidecars, folders, ringtone). May be empty. */
    val path: String = "",
) {
    val contentUri: Uri by lazy {
        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    }
    val artworkUri: Uri by lazy {
        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
    }
}

enum class SortOrder(val labelFa: String) {
    TITLE("عنوان"),
    ARTIST("خواننده"),
    DATE_ADDED("تازه‌ترین‌ها"),
}

/** Pure comparator so sorting is unit-testable without Android. */
object SongSort {
    fun sort(songs: List<Song>, order: SortOrder): List<Song> = when (order) {
        SortOrder.TITLE -> songs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        SortOrder.ARTIST -> songs.sortedWith(
            compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        SortOrder.DATE_ADDED -> songs.sortedByDescending { it.dateAdded }
    }
}