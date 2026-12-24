package ava.music.util

import android.content.Context
import android.net.Uri
import ava.music.App
import ava.music.data.BackupCodec
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One-file backup/restore: playlists, favorites, recents, searches, settings,
 * stats, in-app tags, custom covers and user lyrics. Everything stays on device;
 * the user picks the file location via the system file picker.
 */
object BackupManager {

    fun write(context: Context, uri: Uri): Boolean = runCatching {
        val app = context.applicationContext as App
        val payload = BackupCodec.Payload(
            playlists = app.libraryStore.playlists.value,
            favorites = app.libraryStore.favorites.value,
            recentPlayed = app.libraryStore.recentPlayed.value,
            recentSearches = app.libraryStore.recentSearches.value,
            settingsLines = app.settingsStore.exportLines(),
            statsText = app.statsStore.exportText(),
            tagsText = app.tagStore.exportText(),
            themesText = app.themeStore.exportText(),
        )
        context.contentResolver.openOutputStream(uri)?.use { out ->
            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("backup.txt"))
                zip.write(BackupCodec.encode(payload).toByteArray())
                zip.closeEntry()
                app.coverStore.allCoverFiles().forEach { f ->
                    zip.putNextEntry(ZipEntry("covers/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                app.lyricsStore.allLyricFiles().forEach { f ->
                    zip.putNextEntry(ZipEntry("lyrics/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                app.lyricsStore.allOnlineFiles().forEach { f ->
                    zip.putNextEntry(ZipEntry("lyrics_online/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                app.themeStore.allPhotoFiles().forEach { f ->
                    zip.putNextEntry(ZipEntry("theme_bg/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        } ?: return false
        true
    }.getOrDefault(false)

    /** Returns true on success. Restores only after the payload validates. */
    fun read(context: Context, uri: Uri): Boolean = runCatching {
        val app = context.applicationContext as App
        var payload: BackupCodec.Payload? = null
        val covers = mutableListOf<Pair<String, ByteArray>>()
        val lyrics = mutableListOf<Pair<String, String>>()
        val onlineLyrics = mutableListOf<Pair<String, String>>()
        val themePhotos = mutableListOf<Pair<String, ByteArray>>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.size < 4 * 1024 * 1024) {
                        val bytes = zip.readBytes()
                        when {
                            entry.name == "backup.txt" -> payload = BackupCodec.decode(String(bytes))
                            entry.name.startsWith("covers/") -> covers.add(entry.name.removePrefix("covers/") to bytes)
                            entry.name.startsWith("lyrics/") -> lyrics.add(entry.name.removePrefix("lyrics/") to String(bytes))
                            entry.name.startsWith("lyrics_online/") -> onlineLyrics.add(entry.name.removePrefix("lyrics_online/") to String(bytes))
                            entry.name.startsWith("theme_bg/") -> themePhotos.add(entry.name.removePrefix("theme_bg/") to bytes)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: return false
        val p = payload ?: return false
        app.libraryStore.importAll(p.playlists, p.favorites, p.recentPlayed, p.recentSearches)
        app.settingsStore.importLines(p.settingsLines)
        app.statsStore.importText(p.statsText)
        app.tagStore.importText(p.tagsText)
        // Themes restore, but the private PIN never travels in a backup:
        // locked playlists stay locked and need a PIN on this device.
        app.themeStore.importText(p.themesText)
        covers.forEach { (name, bytes) -> app.coverStore.restoreCover(name, bytes) }
        lyrics.forEach { (name, text) -> app.lyricsStore.restoreLyrics(name, text) }
        onlineLyrics.forEach { (name, text) -> app.lyricsStore.restoreOnlineLyrics(name, text) }
        themePhotos.forEach { (name, bytes) -> app.themeStore.restorePhoto(name, bytes) }
        true
    }.getOrDefault(false)
}