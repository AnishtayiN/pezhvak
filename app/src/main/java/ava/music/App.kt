package ava.music

import android.app.Application
import ava.music.data.CoverStore
import ava.music.data.LibraryStore
import ava.music.data.LockStore
import ava.music.data.LyricsStore
import ava.music.data.MusicRepository
import ava.music.data.SettingsStore
import ava.music.data.StatsStore
import ava.music.data.TagStore
import ava.music.data.ThemeStore
import ava.music.playback.PlayerConnection
import ava.music.util.CrashReporter
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

class App : Application(), ImageLoaderFactory {

    lateinit var repository: MusicRepository
        private set
    lateinit var libraryStore: LibraryStore
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var playerConnection: PlayerConnection
        private set
    lateinit var coverStore: CoverStore
        private set
    lateinit var lyricsStore: LyricsStore
        private set
    lateinit var statsStore: StatsStore
        private set
    lateinit var tagStore: TagStore
        private set
    lateinit var themeStore: ThemeStore
        private set
    lateinit var lockStore: LockStore
        private set

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        repository = MusicRepository(this)
        libraryStore = LibraryStore(this)
        settingsStore = SettingsStore(this)
        playerConnection = PlayerConnection(this)
        coverStore = CoverStore(this)
        lyricsStore = LyricsStore(this)
        statsStore = StatsStore(this)
        tagStore = TagStore(this)
        themeStore = ThemeStore(this)
        lockStore = LockStore(this)
    }

    /**
     * Conservative image pipeline: bounded memory cache, no disk cache
     * (artwork is local); oversized art is always downsampled by Coil to the
     * requested size, so broken/huge images can never OOM the app.
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.15).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("img")).maxSizeBytes(0).build() }
            .crossfade(220)
            .respectCacheHeaders(false)
            .build()
}