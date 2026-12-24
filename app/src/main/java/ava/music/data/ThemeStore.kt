package ava.music.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * User-built custom themes ("تم دلخواه من"), persisted as plain lines.
 * Background photos live in app-private storage; everything is included
 * in the one-file backup. Presets are code-defined in [ThemeSpec].
 */
class ThemeStore(context: Context) {
    private val prefs = context.getSharedPreferences("ava_themes", Context.MODE_PRIVATE)
    val photoDir = File(context.filesDir, "theme_bg").apply { mkdirs() }

    private val _custom = MutableStateFlow(ThemeCodec.decodeAll(prefs.getString(KEY_CUSTOM, null)))
    val custom: StateFlow<List<ThemeSpec>> = _custom

    fun resolve(id: String): ThemeSpec =
        ThemeSpec.preset(id) ?: _custom.value.find { it.id == id } ?: ThemeSpec.PEZHVAK

    fun save(theme: ThemeSpec) {
        _custom.value = _custom.value.filterNot { it.id == theme.id } + theme
        persist()
    }

    fun delete(id: String) {
        _custom.value.find { it.id == id }?.photo?.let { removePhoto(it) }
        _custom.value = _custom.value.filterNot { it.id == id }
        persist()
    }

    fun duplicate(id: String): ThemeSpec? {
        val src = _custom.value.find { it.id == id } ?: ThemeSpec.preset(id) ?: return null
        val newId = "custom_${System.currentTimeMillis()}"
        val copy = src.copy(id = newId, name = src.name + " (کپی)")
        save(copy)
        return copy
    }

    /** Save a background photo (downscaled). Returns the stored file name. */
    fun savePhoto(bitmap: Bitmap): String? = runCatching {
        val name = "photo_${System.currentTimeMillis()}.jpg"
        val max = 1080
        val scaled = if (bitmap.width > max || bitmap.height > max) {
            val f = max.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * f).toInt().coerceAtLeast(1), (bitmap.height * f).toInt().coerceAtLeast(1), true)
        } else bitmap
        File(photoDir, name).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (scaled !== bitmap) scaled.recycle()
        name
    }.getOrNull()

    fun photoFile(name: String): File? =
        File(photoDir, name).takeIf { name.matches(Regex("photo_\\d+\\.jpg")) && it.exists() }

    fun photoUri(name: String): Uri? = photoFile(name)?.let { Uri.fromFile(it) }

    fun removePhoto(name: String) { runCatching { photoFile(name)?.delete() } }

    fun allPhotoFiles(): List<File> = photoDir.listFiles()?.toList() ?: emptyList()

    fun exportText(): String = ThemeCodec.encodeAll(_custom.value)

    fun importText(raw: String) {
        val incoming = ThemeCodec.decodeAll(raw)
        if (incoming.isEmpty()) return
        val merged = _custom.value.filterNot { c -> incoming.any { it.id == c.id } } + incoming
        _custom.value = merged
        persist()
    }

    fun restorePhoto(fileName: String, bytes: ByteArray): Boolean = runCatching {
        if (!fileName.matches(Regex("photo_\\d+\\.jpg"))) return false
        File(photoDir, fileName).writeBytes(bytes)
        true
    }.getOrDefault(false)

    private fun persist() {
        prefs.edit().putString(KEY_CUSTOM, ThemeCodec.encodeAll(_custom.value)).apply()
    }

    companion object { private const val KEY_CUSTOM = "custom_themes" }
}
