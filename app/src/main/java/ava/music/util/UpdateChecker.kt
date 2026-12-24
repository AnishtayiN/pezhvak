package ava.music.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import ava.music.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.coroutineContext

/**
 * In-app updates straight from GitHub Releases — no server of ours, no
 * tracking. Checks at most once a day (or manually), silently skips when
 * offline, downloads the APK with progress and hands it to the installer.
 */
object UpdateChecker {

    const val API_LATEST = "https://api.github.com/repos/AnishtayiN/pezhvak/releases/latest"

    data class UpdateInfo(
        val version: String,      // e.g. "6.2.0" (tag without leading v)
        val notes: String,
        val apkUrl: String,
        val sizeBytes: Long,
    )

    /** Pure semver-ish compare: "6.1.0" vs "6.10.0". Testable. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String): List<Int> =
            v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Fetch latest release info. Returns null when offline / no newer version. */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(API_LATEST).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Pezhvak-Android")
            }
            try {
                if (conn.responseCode != 200) return@runCatching null
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val tag = json.optString("tag_name", "")
                val version = tag.removePrefix("v")
                if (!isNewer(version, BuildConfig.VERSION_NAME)) return@runCatching null
                val assets = json.optJSONArray("assets") ?: return@runCatching null
                var apkUrl: String? = null
                var size = 0L
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url")
                        size = a.optLong("size", 0)
                        break
                    }
                }
                if (apkUrl.isNullOrBlank()) null
                else UpdateInfo(version, json.optString("body", ""), apkUrl, size)
            } finally { conn.disconnect() }
        }.getOrNull()
    }

    /** Download the APK to cache with progress callback (0..100). Null on failure. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "update").apply { mkdirs() }
                val target = File(dir, "pezhvak-${info.version}.apk")
                if (target.exists() && info.sizeBytes > 0 && target.length() == info.sizeBytes) {
                    onProgress(100); return@runCatching target
                }
                val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000; readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Pezhvak-Android")
                }
                try {
                    if (conn.responseCode != 200) return@runCatching null
                    val total = if (conn.contentLengthLong > 0) conn.contentLengthLong else info.sizeBytes
                    var read = 0L
                    var lastPct = -1
                    conn.inputStream.use { input ->
                        target.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (coroutineContext.isActive) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                read += n
                                if (total > 0) {
                                    val pct = (read * 100 / total).toInt().coerceIn(0, 100)
                                    if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                                }
                            }
                        }
                    }
                    if (!coroutineContext.isActive) { target.delete(); return@runCatching null }
                    if (total > 0 && read < total) { target.delete(); return@runCatching null }
                    onProgress(100)
                    target
                } finally { conn.disconnect() }
            }.getOrNull()
        }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Persian-guided permission screen for "install unknown apps". */
    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    /** Hand the downloaded APK to the system installer. */
    fun install(context: Context, file: File): Boolean = runCatching {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)
}
