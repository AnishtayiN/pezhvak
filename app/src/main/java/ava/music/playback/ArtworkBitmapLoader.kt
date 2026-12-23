package ava.music.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import ava.music.R
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors

/**
 * Loads notification / lock-screen artwork from content:// URIs with strict
 * downsampling. Broken, missing or oversized artwork falls back to the
 * default art instead of crashing or OOM-ing.
 */
@OptIn(UnstableApi::class)
class ArtworkBitmapLoader(private val context: Context) : BitmapLoader {

    private val executor = Executors.newSingleThreadExecutor()

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        submit {
            safeDecode {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
                }
                BitmapFactory.decodeByteArray(data, 0, data.size, opts)
            }
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        submit {
            safeDecode {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
                    }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }
            }
        }

    private fun submit(block: () -> Bitmap?): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            future.set(block() ?: fallback())
        }
        return future
    }

    private fun safeDecode(block: () -> Bitmap?): Bitmap? =
        try {
            block()
        } catch (t: Throwable) {
            null // includes OOM from pathological files; fall back to default art
        }

    private fun sampleSize(w: Int, h: Int): Int {
        if (w <= 0 || h <= 0) return 1
        var sample = 1
        while (w / (sample * 2) >= MAX_PX && h / (sample * 2) >= MAX_PX) sample *= 2
        return sample
    }

    private fun fallback(): Bitmap {
        val drawable = ContextCompat.getDrawable(context, R.drawable.artwork_placeholder)!!
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, 192, 192)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        private const val MAX_PX = 512
    }
}