package ava.music.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import ava.music.R
import java.io.File

/** Shareable "پژواک من" stats card and song card images — generated on device. */
object ShareCards {

    private fun font(context: Context, bold: Boolean) =
        ResourcesCompat.getFont(context, if (bold) R.font.vazirmatn_bold else R.font.vazirmatn_medium)

    private fun drawText(canvas: Canvas, text: String, cx: Float, y: Float, size: Float, color: Int, context: Context, bold: Boolean, maxWidth: Int): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = font(context, bold)
            textAlign = Paint.Align.CENTER
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(cx - maxWidth / 2f, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }

    private fun background(canvas: Canvas, w: Int, h: Int, accent: Int) {
        val paint = Paint()
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(Color.parseColor("#0B0716"), Color.parseColor("#2A1266"), Color.parseColor("#1E3A8A")),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        glow.shader = android.graphics.RadialGradient(w * 0.8f, h * 0.12f, w * 0.7f,
            (accent and 0x00FFFFFF) or 0x55000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(w * 0.8f, h * 0.12f, w * 0.7f, glow)
    }

    fun songCard(context: Context, title: String, artist: String, artwork: Bitmap?, accent: Int): Bitmap {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        background(c, w, h, accent)
        artwork?.let {
            val size = 680
            val scaled = Bitmap.createScaledBitmap(it, size, size, true)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            c.drawBitmap(scaled, (w - size) / 2f, 120f, paint)
            if (scaled !== it) scaled.recycle()
        }
        var y = 880f
        y = drawText(c, title, w / 2f, y, 64f, Color.WHITE, context, true, 920) + 16f
        drawText(c, artist, w / 2f, y, 44f, Color.parseColor("#ABA6C4"), context, false, 920)
        drawText(c, "پژواک | Pezhvak", w / 2f, h - 110f, 38f, accent or 0xFF000000.toInt(), context, true, 900)
        return bmp
    }

    fun statsCard(context: Context, totalSec: Long, songCount: Int, topSong: String, topArtist: String, accent: Int): Bitmap {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        background(c, w, h, accent)
        drawText(c, "پژواکِ من", w / 2f, 130f, 88f, Color.WHITE, context, true, 920)
        val hours = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        val timeFa = Format.persianDigits("$hours") + " ساعت و " + Format.persianDigits("$mins") + " دقیقه"
        var y = 330f
        y = drawText(c, "زمان گوش دادن", w / 2f, y, 42f, Color.parseColor("#ABA6C4"), context, false, 900) + 8f
        y = drawText(c, timeFa, w / 2f, y, 66f, accent or 0xFF000000.toInt(), context, true, 940) + 60f
        y = drawText(c, "آهنگ‌های کتابخانه", w / 2f, y, 42f, Color.parseColor("#ABA6C4"), context, false, 900) + 8f
        y = drawText(c, Format.count(songCount), w / 2f, y, 66f, Color.WHITE, context, true, 900) + 60f
        y = drawText(c, "آهنگ برتر", w / 2f, y, 42f, Color.parseColor("#ABA6C4"), context, false, 900) + 8f
        y = drawText(c, topSong, w / 2f, y, 52f, Color.WHITE, context, true, 920) + 40f
        y = drawText(c, "خواننده برتر", w / 2f, y, 42f, Color.parseColor("#ABA6C4"), context, false, 900) + 8f
        drawText(c, topArtist, w / 2f, y, 52f, Color.WHITE, context, true, 920)
        drawText(c, "پژواک | Pezhvak", w / 2f, h - 110f, 38f, Color.parseColor("#ABA6C4"), context, true, 900)
        return bmp
    }

    /** Save to cache and return a shareable content URI (FileProvider). */
    fun shareUri(context: Context, bmp: Bitmap, name: String): Uri? = runCatching {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "$name.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

    fun shareIntent(uri: Uri): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
}