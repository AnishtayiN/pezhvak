package ava.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * Custom cover images, stored in app-private storage (survives restart,
 * update and rescan; audio files are never modified).
 * Files: covers/song_<id>.jpg and covers/playlist_<id>.jpg
 */
class CoverStore(context: Context) {
    private val dir = File(context.filesDir, "covers").apply { mkdirs() }

    fun songCoverFile(songId: Long): File = File(dir, "song_$songId.jpg")
    fun playlistCoverFile(playlistId: Long): File = File(dir, "playlist_$playlistId.jpg")

    fun hasSongCover(songId: Long): Boolean = songCoverFile(songId).exists()
    fun hasPlaylistCover(playlistId: Long): Boolean = playlistCoverFile(playlistId).exists()

    fun songCoverUri(songId: Long): Uri? =
        songCoverFile(songId).takeIf { it.exists() }?.let { Uri.fromFile(it) }

    fun playlistCoverUri(playlistId: Long): Uri? =
        playlistCoverFile(playlistId).takeIf { it.exists() }?.let { Uri.fromFile(it) }

    /** Effective artwork for a song: custom cover first, embedded album art otherwise. */
    fun effectiveArtwork(song: Song): Uri = songCoverUri(song.id) ?: song.artworkUri

    /** Save a cropped square bitmap, downscaled + compressed. Never throws. */
    fun saveSongCover(songId: Long, bitmap: Bitmap): Boolean = save(songCoverFile(songId), bitmap)
    fun savePlaylistCover(playlistId: Long, bitmap: Bitmap): Boolean = save(playlistCoverFile(playlistId), bitmap)

    fun removeSongCover(songId: Long) { runCatching { songCoverFile(songId).delete() } }
    fun removePlaylistCover(playlistId: Long) { runCatching { playlistCoverFile(playlistId).delete() } }

    fun allCoverFiles(): List<File> = dir.listFiles()?.toList() ?: emptyList()

    /** Restore from backup bytes (already validated as an image by the caller). */
    fun restoreCover(fileName: String, bytes: ByteArray): Boolean = runCatching {
        if (!fileName.matches(Regex("(song|playlist)_\\d+\\.jpg"))) return false
        File(dir, fileName).writeBytes(bytes)
        true
    }.getOrDefault(false)

    private fun save(target: File, bitmap: Bitmap): Boolean = runCatching {
        val scaled = if (bitmap.width > MAX_PX) {
            Bitmap.createScaledBitmap(bitmap, MAX_PX, MAX_PX, true)
        } else bitmap
        target.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        if (scaled !== bitmap) scaled.recycle()
        true
    }.getOrDefault(false)

    companion object {
        const val MAX_PX = 512

        /** Decode any image URI downsampled to at most [maxPx], crash-proof. */
        fun decodeSafe(context: Context, uri: Uri, maxPx: Int): Bitmap? = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }.getOrNull()
    }
}