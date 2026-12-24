package ava.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.LrcParser
import ava.music.data.Lyrics
import ava.music.data.LyricsOverlayLogic
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.theme.LocalAvaExtras
import kotlinx.coroutines.launch

/**
 * v6.2 «روی کاور» lyrics: synced lines overlaid on the album artwork.
 * The cover stays visible behind a soft dark gradient; the current line is
 * large and bright, neighbors smaller and faded, with smooth auto-scroll.
 * Tap a line to seek. Plain lyrics scroll manually with no fake highlighting.
 * The list itself doesn't steal drags in synced mode, so artwork swipe
 * gestures (next/previous/close) keep working everywhere except line taps.
 */
@Composable
fun ArtworkLyricsOverlay(
    vm: AppViewModel,
    song: Song,
    circle: Boolean,
    onHide: () -> Unit,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalAvaExtras.current
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    var reloadKey by remember { mutableIntStateOf(0) }

    // null = still loading (late loads never crash or flash a broken area)
    val lyrics by produceState<Lyrics?>(null, song.id, reloadKey) {
        value = null
        value = vm.loadLyrics(song)
    }
    val shape = if (circle) CircleShape else RoundedCornerShape(30.dp)

    Box(modifier.clip(shape), contentAlignment = Alignment.Center) {
        // Soft dark scrim — readable on any cover, in any theme. Depth follows
        // the theme's background-darken setting; the artwork stays visible.
        val scrim = (0.38f + extras.bgDarken * 0.30f).coerceIn(0.35f, 0.72f)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = scrim * 0.75f),
                    0.5f to Color.Black.copy(alpha = scrim),
                    1f to Color.Black.copy(alpha = scrim * 0.75f),
                )
            )
        )

        val l = lyrics
        when {
            l == null -> {
                // gentle loading pulse
                Text(
                    "در حال بارگذاری متن…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }

            l.lines.isEmpty() -> {
                OverlayEmptyState(
                    song = song,
                    vm = vm,
                    onOpenSheet = onOpenSheet,
                    onFound = { reloadKey++ },
                )
            }

            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val listState = rememberLazyListState()
                val synced = l.synced
                val activeIndex = remember(l, ui.positionMs) { LrcParser.activeIndex(l, ui.positionMs) }
                val centerIndex = remember(l, ui.positionMs) { LyricsOverlayLogic.centerIndex(l, ui.positionMs) }
                val density = androidx.compose.ui.platform.LocalDensity.current
                // Half-viewport padding keeps the active line centered.
                val halfPad = if (synced) maxHeight / 2 else 26.dp
                val lineHalfOffset = with(density) { -20.dp.roundToPx() }
                LaunchedEffect(centerIndex, halfPad) {
                    if (centerIndex >= 0) listState.animateScrollToItem(centerIndex, lineHalfOffset)
                }
                val activeSize = MaterialTheme.typography.headlineSmall.fontSize
                val neighborSize = MaterialTheme.typography.bodyMedium.fontSize

                LazyColumn(
                    state = listState,
                    // Synced: programmatic auto-scroll only — drags fall through
                    // to the artwork gestures. Plain: manual scrolling.
                    userScrollEnabled = !synced,
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = halfPad),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(l.lines) { i, line ->
                        val active = synced && i == activeIndex
                        val distance = if (synced) kotlin.math.abs(i - activeIndex.coerceAtLeast(0)) else 0
                        val alpha = when {
                            active -> 1f
                            !synced -> 0.85f
                            distance == 1 -> 0.62f
                            distance == 2 -> 0.42f
                            else -> 0.28f
                        }
                        val rtl = remember(line.text) { LyricsOverlayLogic.isRtlLine(line.text) }
                        AnimatedContent(
                            targetState = active,
                            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(260)) },
                            label = "lyricLine",
                        ) { isActive ->
                            Text(
                                line.text.ifEmpty { "♪" },
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = line.timeMs >= 0) { vm.seekTo(line.timeMs) }
                                    .padding(vertical = 3.dp, horizontal = 6.dp),
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                fontSize = if (isActive) activeSize else neighborSize,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = Color.White.copy(alpha = alpha),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr,
                                    shadow = if (isActive) Shadow(
                                        color = artColors.primary.copy(alpha = 0.9f),
                                        blurRadius = 22f,
                                    ) else Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f),
                                ),
                            )
                        }
                    }
                }
                // soft edge fades so lines melt into the cover
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(46.dp)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)))
                )
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(46.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))))
                )
            }
        }

        // Quick toggle: hide the overlay without leaving the screen.
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                .size(32.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f))
                .clickable(onClick = onHide),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.VisibilityOff, "پنهان کردن متن روی کاور",
                Modifier.size(17.dp), tint = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

/** Gentle «no lyrics found» state with search / add actions — never blank. */
@Composable
private fun OverlayEmptyState(
    song: Song,
    vm: AppViewModel,
    onOpenSheet: () -> Unit,
    onFound: () -> Unit,
) {
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var searching by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.MusicNote, null,
            Modifier.size(34.dp), tint = Color.White.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "متنی پیدا نشد",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.9f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "آنلاین جست‌وجو کنید یا خودتان متن را اضافه کنید.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OverlayChip(
                icon = { Icon(Icons.Rounded.Search, null, Modifier.size(15.dp), tint = artColors.primary) },
                text = if (searching) "در حال جست‌وجو…" else "جست‌وجوی آنلاین",
                onClick = {
                    if (!searching) {
                        searching = true
                        scope.launch {
                            val found = vm.retryOnlineLyrics(song)
                            searching = false
                            if (found != null) { onFound(); vm.notify("متن آنلاین پیدا شد") }
                            else vm.notify("متن آنلاین هم پیدا نشد")
                        }
                    }
                },
            )
            OverlayChip(
                icon = { Icon(Icons.Rounded.Add, null, Modifier.size(15.dp), tint = artColors.primary) },
                text = "افزودن متن",
                onClick = onOpenSheet,
            )
        }
    }
}

@Composable
private fun OverlayChip(icon: @Composable () -> Unit, text: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.92f))
    }
}
