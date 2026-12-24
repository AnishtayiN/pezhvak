package ava.music.data

import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

sealed interface ScanUpdate {
    /** Progressive batch: songs collected so far (basic info only, no artwork). */
    data class Batch(val songs: List<Song>) : ScanUpdate
    data class Done(val songs: List<Song>) : ScanUpdate
    data class Failed(val messageFa: String, val cause: Throwable?) : ScanUpdate
}

class MusicRepository(private val context: Context) {

    /**
     * Scans MediaStore in small batches so even huge libraries never block the
     * UI or spike memory. Artwork is intentionally NOT read here; it is loaded
     * lazily per-item by the image loader.
     */
    fun scan(order: SortOrder): Flow<ScanUpdate> = flow {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = when (order) {
            SortOrder.TITLE -> "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            SortOrder.ARTIST -> "${MediaStore.Audio.Media.ARTIST} COLLATE NOCASE ASC, ${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            SortOrder.DATE_ADDED -> "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        }
        val songs = ArrayList<Song>(256)
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection, selection, null, sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                var sinceEmit = 0
                while (cursor.moveToNext()) {
                    val song = runCatching {
                        Song(
                            id = cursor.getLong(idCol),
                            title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "آهنگ بی‌نام",
                            artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "خواننده ناشناس",
                            album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() } ?: "آلبوم ناشناس",
                            albumId = cursor.getLong(albumIdCol),
                            durationMs = cursor.getLong(durationCol).coerceAtLeast(0),
                            dateAdded = cursor.getLong(dateCol),
                            path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else "",
                        )
                    }.getOrNull() ?: continue // skip malformed rows, never crash
                    songs.add(song)
                    sinceEmit++
                    if (sinceEmit >= BATCH_SIZE) {
                        emit(ScanUpdate.Batch(ArrayList(songs)))
                        sinceEmit = 0
                    }
                }
            }
            emit(ScanUpdate.Done(ArrayList(songs)))
        } catch (e: SecurityException) {
            emit(ScanUpdate.Failed("دسترسی به فایل‌های صوتی داده نشده است.", e))
        } catch (e: Exception) {
            emit(ScanUpdate.Failed("خواندن کتابخانه موسیقی ممکن نشد. دوباره تلاش کنید.", e))
        }
    }.flowOn(Dispatchers.IO)

    /** File path of one song (for sidecar lyrics in the service). Empty when unknown. */
    fun pathOf(songId: Long): String = runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media.DATA),
            "${MediaStore.Audio.Media._ID} = ?",
            arrayOf(songId.toString()),
            null,
        )?.use { if (it.moveToFirst()) it.getString(0) ?: "" else "" } ?: ""
    }.getOrDefault("")

    companion object {
        private const val BATCH_SIZE = 80
    }
}