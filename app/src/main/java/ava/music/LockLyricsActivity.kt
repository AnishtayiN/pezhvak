package ava.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.LrcParser
import ava.music.data.Lyrics
import ava.music.data.Prefs
import ava.music.data.Song
import ava.music.ui.components.rtlMirror
import ava.music.ui.theme.AvaTheme
import ava.music.ui.theme.LocalAvaExtras
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Full-screen lyrics over the lock screen (optional, default off).
 * Blurred artwork, glowing current line, faded neighbors, big controls.
 * Battery-safe: ticks only while visible; private songs show nothing.
 */
class LockLyricsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as App
        val overLock = app.settingsStore.extraBool(Prefs.LOCK_LYRICS_VIEW, false)
        if (overLock && android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        setContent {
            val spec by app.themeStore.let { store ->
                kotlinx.coroutines.flow.combine(
                    app.settingsStore.extras, store.custom,
                ) { extras, custom ->
                    val id = extras[Prefs.THEME_ID] ?: "pezhvak"
                    ava.music.data.ThemeSpec.preset(id) ?: custom.find { it.id == id } ?: ava.music.data.ThemeSpec.PEZHVAK
                }.collectAsStateWithLifecycle(initialValue = ava.music.data.ThemeSpec.PEZHVAK)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AvaTheme(spec) {
                    LockLyricsContent(app, overLock) { finish() }
                }
            }
        }
    }
}

@Composable
private fun LockLyricsContent(app: App, overLock: Boolean, onClose: () -> Unit) {
    val extras = LocalAvaExtras.current
    val controller = app.playerConnection.controller.collectAsStateWithLifecycle().value
    var positionMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var mediaId by remember { mutableStateOf<String?>(null) }

    // Light ticker, only while this screen is composed (visible).
    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                positionMs = it.currentPosition.coerceAtLeast(0)
                playing = it.isPlaying
                mediaId = it.currentMediaItem?.mediaId
            }
            delay(400)
        }
    }

    val songId = mediaId?.toLongOrNull()
    val lockedIds = app.libraryStore.playlists.collectAsStateWithLifecycle().value
        .filter { it.locked }.flatMap { it.songIds }.toSet()
    val unlocked by app.lockStore.unlocked.collectAsStateWithLifecycle()
    val private = songId != null && songId in lockedIds && !unlocked

    val lyrics by produceState(Lyrics.EMPTY, songId, private) {
        value = if (songId == null || private) Lyrics.EMPTY
        else {
            val title = app.playerConnection.controller.value?.mediaMetadata?.title?.toString() ?: ""
            withContext(Dispatchers.IO) {
                runCatching {
                    val path = app.repository.pathOf(songId)
                    app.lyricsStore.load(Song(songId, title, "", "", 0, 0, 0, path))
                }.getOrDefault(Lyrics.EMPTY)
            }
        }
    }
    val activeIndex = remember(lyrics, positionMs) { LrcParser.activeIndex(lyrics, positionMs) }

    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().background(bg)) {
        // blurred artwork backdrop (tiny decode upscaled — cheap on all APIs)
        val artUri = remember(mediaId) { app.playerConnection.controller.value?.mediaMetadata?.artworkUri }
        if (!private && artUri != null) {
            AsyncImage(
                model = ImageRequest.Builder(app).data(artUri).size(Size(40, 40))
                    .placeholder(android.R.color.transparent).error(android.R.color.transparent).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(bg.copy(alpha = 0.55f), bg.copy(alpha = 0.88f)))
            )
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "بستن", Modifier.size(26.dp)) }
                Spacer(Modifier.weight(1f))
                if (!overLock) {
                    Text(
                        "برای نمایش روی صفحه قفل، از تنظیمات فعالش کنید",
                        style = MaterialTheme.typography.labelSmall, color = extras.textDim,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            when {
                private -> Text(
                    "متن این آهنگ خصوصی است",
                    style = MaterialTheme.typography.titleLarge, color = extras.textDim, textAlign = TextAlign.Center,
                )
                lyrics.lines.isEmpty() -> Text(
                    "متن هم‌زمان برای این آهنگ نیست",
                    style = MaterialTheme.typography.titleMedium, color = extras.textDim, textAlign = TextAlign.Center,
                )
                else -> {
                    Text(
                        lyrics.lines.getOrNull(activeIndex - 1)?.text ?: "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extras.textDim.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center, maxLines = 2,
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        lyrics.lines.getOrNull(activeIndex)?.text ?: "♪",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            brush = extras.gradient, fontWeight = FontWeight.Bold,
                        ),
                        fontSize = 27.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        lyrics.lines.getOrNull(activeIndex + 1)?.text ?: "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extras.textDim.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center, maxLines = 2,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    controller?.let {
                        if (it.currentPosition > 3000) it.seekTo(0)
                        else if (it.hasPreviousMediaItem()) { it.seekToPreviousMediaItem(); it.prepare(); it.play() }
                    }
                }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "قبلی", Modifier.size(40.dp).rtlMirror(), tint = extras.textDim)
                }
                Box(
                    Modifier.size(76.dp).clip(CircleShape).background(extras.gradient)
                        .clickable {
                            controller?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == androidx.media3.common.Player.STATE_IDLE) it.prepare(); it.play() } }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (playing) "توقف" else "پخش",
                        Modifier.size(42.dp), tint = Color.White,
                    )
                }
                IconButton(onClick = {
                    controller?.let { if (it.hasNextMediaItem()) { it.seekToNextMediaItem(); it.prepare(); it.play() } }
                }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Rounded.SkipNext, "بعدی", Modifier.size(40.dp).rtlMirror(), tint = extras.textDim)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
