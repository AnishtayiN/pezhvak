package ava.music.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import ava.music.data.LyricsOverlayLogic
import ava.music.data.LyricsPosition
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.ArtworkLyricsOverlay
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GlowingWaveform
import ava.music.ui.components.SongArtwork
import ava.music.ui.components.pressScale
import ava.music.ui.components.rtlMirror
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class TrackText(val id: String?, val title: String, val artist: String)

@Composable
fun NowPlayingScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onLyrics: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenCar: () -> Unit = {},
) {
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val sleepRemaining by vm.sleepRemaining.collectAsStateWithLifecycle()
    val sleepEndOfTrack by vm.sleepEndOfTrack.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val rotateCover by vm.settings.rotateCover.collectAsStateWithLifecycle()
    val extrasMap by vm.settings.extras.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val visStyle = vm.settings.extraInt(ava.music.data.Prefs.VIS_STYLE, 0)
    val speed = vm.settings.extraFloat(ava.music.data.Prefs.SPEED, 1f)
    val pitch = vm.settings.extraFloat(ava.music.data.Prefs.PITCH, 1f)
    val waveform by vm.waveform.collectAsStateWithLifecycle()
    val waveformOn = vm.settings.extraBool(ava.music.data.Prefs.WAVEFORM_SEEK, true)
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val song = vm.currentSong
    var showSleepDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showLyricsChooser by remember { mutableStateOf(false) }
    val lyricsPos = LyricsPosition.fromKey(extrasMap[ava.music.data.Prefs.LYRICS_POS])
    var overlayHidden by remember { mutableStateOf(false) }
    var heartBurst by remember { mutableStateOf(false) }
    LaunchedEffect(heartBurst) {
        if (heartBurst) { kotlinx.coroutines.delay(750); heartBurst = false }
    }

    val glowA by androidx.compose.animation.animateColorAsState(artColors.primary, tween(900), label = "glowA")
    val glowB by androidx.compose.animation.animateColorAsState(artColors.secondary, tween(900), label = "glowB")
    val bg = MaterialTheme.colorScheme.background

    Box(Modifier.fillMaxSize().background(bg)) {
        // Blurred artwork backdrop: tiny decode upscaled = natural soft blur (cheap on all APIs)
        if (song != null) {
            val bgArt = remember(song.id, coverRev) {
                (context.applicationContext as ava.music.App).coverStore.effectiveArtwork(song)
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(bgArt).size(Size(40, 40)).crossfade(true)
                    .placeholder(android.R.color.transparent).error(android.R.color.transparent).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.5f },
            )
        }
        MovingGlows(glowA, glowB, ui.isPlaying, Modifier.fillMaxSize())
        // Readability scrim
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.42f),
                    0.5f to bg.copy(alpha = 0.70f),
                    1f to bg.copy(alpha = 0.93f),
                )
            )
        )

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Rounded.ExpandMore, "بازگشت", Modifier.size(30.dp)) }
                Text(
                    "در حال پخش",
                    style = MaterialTheme.typography.labelLarge,
                    color = extras.textDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.settings.setExtra(ava.music.data.Prefs.VIS_STYLE, ((visStyle + 1) % 3).toString()) }) {
                    Icon(Icons.Rounded.GraphicEq, "سبک ویژوالایزر", Modifier.size(22.dp), tint = glowA)
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, "صف پخش", Modifier.size(23.dp))
                }
                IconButton(onClick = { vm.settings.setRotateCover(!rotateCover) }) {
                    Icon(
                        Icons.Rounded.Album, "چرخش کاور", Modifier.size(23.dp),
                        tint = if (rotateCover) glowA else extras.textDim,
                    )
                }
                IconButton(onClick = { song?.let(onAddToPlaylist) }, enabled = song != null) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "افزودن به فهرست", Modifier.size(24.dp))
                }
            }

            Spacer(Modifier.height(6.dp))

            // --- Huge artwork: spring-in on track change, optional vinyl rotation ---
            // Gestures: swipe left/right = next/prev, swipe up = lyrics, swipe down = close,
            // double-tap = favorite with a heart burst.
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = song,
                transitionSpec = {
                    (fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 14 }) togetherWith
                        (fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 14 })
                },
                label = "artwork",
                modifier = Modifier.fillMaxSize()
                    .pointerInput(song?.id) {
                        var dx = 0f; var dy = 0f
                        detectDragGestures(
                            onDragStart = { _ -> dx = 0f; dy = 0f },
                            onDrag = { change, drag -> change.consume(); dx += drag.x; dy += drag.y },
                            onDragEnd = {
                                if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                    if (dx < -120) vm.next() else if (dx > 120) vm.previous()
                                } else {
                                    if (dy < -120) onLyrics() else if (dy > 120) onBack()
                                }
                            },
                        )
                    }
                    .pointerInput(song?.id, lyricsPos) {
                        detectTapGestures(
                            onDoubleTap = { _ ->
                                song?.let { vm.library.toggleFavorite(it.id); heartBurst = true }
                            },
                            onLongPress = { _ ->
                                // Quick toggle of the on-artwork lyrics overlay.
                                if (lyricsPos == LyricsPosition.ARTWORK) overlayHidden = !overlayHidden
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { targetSong ->
                val scale = remember(targetSong?.id) { Animatable(0.93f) }
                LaunchedEffect(targetSong?.id) {
                    scale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 280f))
                }
                if (rotateCover) {
                    RotatingArtwork(
                        targetSong, ui.isPlaying, glowA,
                        Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true)
                            .graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                        coverRev,
                    )
                } else {
                    Column(
                        Modifier.fillMaxSize().graphicsLayer { scaleX = scale.value; scaleY = scale.value },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SongArtwork(
                            song = targetSong,
                            corner = 30.dp,
                            maxPx = 1024,
                            coverRev = coverRev,
                            modifier = Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true)
                                .shadow(30.dp, RoundedCornerShape(30.dp), ambientColor = glowA, spotColor = glowA),
                        )
                        // Soft reflection under the cover
                        if (targetSong != null) {
                            val reflectArt = remember(targetSong.id, coverRev) {
                                (context.applicationContext as ava.music.App).coverStore.effectiveArtwork(targetSong)
                            }
                            Box(Modifier.fillMaxWidth(0.82f).height(46.dp).padding(top = 4.dp)) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(reflectArt).size(Size(128, 128)).crossfade(true)
                                        .placeholder(android.R.color.transparent).error(android.R.color.transparent).build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                        .graphicsLayer { scaleY = -1f; alpha = 0.20f },
                                )
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(listOf(Color.Transparent, bg))
                                    )
                                )
                            }
                        }
                    }
                }
            }
            // Heart burst on double-tap favorite
            androidx.compose.animation.AnimatedVisibility(
                visible = heartBurst,
                enter = androidx.compose.animation.scaleIn(tween(260)) + fadeIn(tween(200)),
                exit = fadeOut(tween(420)),
            ) {
                Icon(
                    Icons.Rounded.Favorite, null,
                    Modifier.size(120.dp).graphicsLayer { alpha = 0.9f },
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
            // --- v6.2 «روی کاور» lyrics overlay (private/locked songs: song == null → hidden) ---
            androidx.compose.animation.AnimatedVisibility(
                visible = LyricsOverlayLogic.shouldShowOverlay(lyricsPos, song != null, overlayHidden),
                enter = fadeIn(tween(320)) + scaleIn(tween(320), initialScale = 0.96f),
                exit = fadeOut(tween(220)) + scaleOut(tween(220), targetScale = 0.96f),
                modifier = if (rotateCover) Modifier.align(Alignment.Center)
                else Modifier.align(Alignment.TopCenter).padding(bottom = 50.dp),
            ) {
                song?.let { s ->
                    ArtworkLyricsOverlay(
                        vm = vm,
                        song = s,
                        circle = rotateCover,
                        onHide = { overlayHidden = true },
                        onOpenSheet = onLyrics,
                        modifier = Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true),
                    )
                }
            }
            // Small chip to bring the overlay back after the quick hide.
            androidx.compose.animation.AnimatedVisibility(
                visible = lyricsPos == LyricsPosition.ARTWORK && song != null && overlayHidden,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            ) {
                GlassCard(
                    Modifier.clip(RoundedCornerShape(50)).clickable { overlayHidden = false },
                    corner = 50.dp,
                ) {
                    Row(
                        Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Lyrics, "نمایش متن روی کاور", Modifier.size(16.dp), tint = glowA)
                        Spacer(Modifier.width(6.dp))
                        Text("نمایش متن", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                    }
                }
            }
            }

            Spacer(Modifier.height(10.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = TrackText(
                            id = ui.mediaId,
                            title = song?.title ?: ui.title.ifEmpty { "آهنگی انتخاب نشده" },
                            artist = song?.artist ?: ui.artist,
                        ),
                        transitionSpec = {
                            (fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 3 }) togetherWith
                                (fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 3 })
                        },
                        label = "title",
                    ) { track ->
                        Column {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500),
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                track.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.textDim,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                val isFav = song != null && song.id in favorites
                val favScale by androidx.compose.animation.core.animateFloatAsState(
                    if (isFav) 1.15f else 1f, spring(dampingRatio = 0.45f), label = "fav"
                )
                IconButton(onClick = { song?.let { vm.library.toggleFavorite(it.id) } }, enabled = song != null) {
                    Icon(
                        if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        "علاقه‌مندی",
                        Modifier.size(27.dp).graphicsLayer { scaleX = favScale; scaleY = favScale },
                        tint = if (isFav) MaterialTheme.colorScheme.secondary else extras.textDim,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            GlowingWaveform(
                playing = ui.isPlaying,
                modifier = Modifier.fillMaxWidth().height(42.dp),
                colorA = if (extras.visCover) glowA else extras.gradientColors[0],
                colorB = if (extras.visCover) glowB else extras.gradientColors[1],
                style = visStyle,
            )
            Spacer(Modifier.height(8.dp))

            // --- Premium glass control panel ---
            GlassCard(Modifier.fillMaxWidth(), corner = 28.dp, strong = true) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    val peaks = waveform
                    if (waveformOn && peaks != null && ui.durationMs > 0) {
                        ava.music.ui.components.WaveformSeekBar(
                            peaks = peaks,
                            positionMs = ui.positionMs,
                            durationMs = ui.durationMs,
                            enabled = ui.hasItems,
                            glow = glowA,
                            glowB = glowB,
                            onSeek = { vm.seekTo(it) },
                        )
                    } else {
                        SeekBar(
                            positionMs = ui.positionMs,
                            durationMs = ui.durationMs,
                            enabled = ui.hasItems,
                            glow = glowA,
                            glowB = glowB,
                            onSeek = { vm.seekTo(it) },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    ControlsRow(vm, ui.isPlaying, ui.shuffle, ui.repeatMode, glowA, glowB)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { showLyricsChooser = true }) {
                    Icon(
                        Icons.Rounded.Lyrics, "متن آهنگ", Modifier.size(22.dp),
                        tint = if (lyricsPos != LyricsPosition.OFF) glowA else extras.textDim,
                    )
                }
                TextButton(onClick = { showSpeedDialog = true }) {
                    Text(
                        "${Format.persianDigits(String.format(java.util.Locale.US, "%.2g", speed))}× سرعت",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (speed != 1f) glowA else extras.textDim,
                    )
                }
                IconButton(onClick = { showSleepDialog = true }) {
                    Icon(
                        Icons.Rounded.Bedtime, "تایمر خواب", Modifier.size(22.dp),
                        tint = if (sleepRemaining != null || sleepEndOfTrack) glowA else extras.textDim,
                    )
                }
                if (sleepRemaining != null) {
                    Text(
                        "تایمر خواب: ${Format.minutesSeconds(sleepRemaining!!)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = glowA,
                    )
                } else if (sleepEndOfTrack) {
                    Text("خواب: پایان آهنگ", style = MaterialTheme.typography.labelMedium, color = glowA)
                }
                IconButton(onClick = onOpenCar) {
                    Icon(Icons.Rounded.DirectionsCar, "حالت خودرو", Modifier.size(22.dp), tint = extras.textDim)
                }
            }
        }
    }

    if (showSleepDialog) {
        AvaDialog(
            onDismiss = { showSleepDialog = false },
            title = "تایمر خواب",
            dismissText = "بستن",
        ) {
            Column {
                Text("پخش پس از مدت انتخاب‌شده به‌آرامی متوقف می‌شود.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    vm.startSleepEndOfTrack()
                    showSleepDialog = false
                    vm.notify("پخش در پایان این آهنگ متوقف می‌شود")
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("تا پایان همین آهنگ", color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
                }
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    TextButton(
                        onClick = {
                            vm.startSleepTimer(m)
                            showSleepDialog = false
                            vm.notify("تایمر خواب تنظیم شد")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("${Format.count(m)} دقیقه", color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (sleepRemaining != null || sleepEndOfTrack) {
                    TextButton(onClick = { vm.cancelSleepTimer(); showSleepDialog = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("لغو تایمر", color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }

    if (showLyricsChooser) {
        AvaDialog(
            onDismiss = { showLyricsChooser = false },
            title = "نمایش متن آهنگ",
            dismissText = "بستن",
        ) {
            Column {
                Text(
                    "جای نمایش متن در صفحه پخش را انتخاب کنید؛ انتخاب شما ذخیره می‌شود.",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
                Spacer(Modifier.height(8.dp))
                LyricsPosition.entries.forEach { pos ->
                    val selected = lyricsPos == pos
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable {
                                vm.settings.setExtra(ava.music.data.Prefs.LYRICS_POS, pos.key)
                                overlayHidden = false
                                showLyricsChooser = false
                                if (pos == LyricsPosition.SECTION) onLyrics()
                            }
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                            null, Modifier.size(20.dp),
                            tint = if (selected) glowA else extras.textDim,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pos.labelFa, style = MaterialTheme.typography.bodyLarge)
                            Text(pos.hintFa, style = MaterialTheme.typography.bodySmall, color = extras.textDim)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { showLyricsChooser = false; onLyrics() }, modifier = Modifier.fillMaxWidth()) {
                    Text("باز کردن بخش کامل متن (ویرایش / افزودن)", color = glowA)
                }
            }
        }
    }

    if (showSpeedDialog) {
        AvaDialog(
            onDismiss = { showSpeedDialog = false },
            title = "سرعت و کوک صدا",
            confirmText = "بازنشانی",
            onConfirm = { vm.setSpeed(1f); vm.setPitch(1f) },
            dismissText = "بستن",
        ) {
            Column {
                Text("پیش‌تنظیم‌ها", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ava.music.ui.AppViewModel.SlowPresets.ALL.keys.forEach { key ->
                        val active = ava.music.ui.AppViewModel.SlowPresets.activeKey(speed, pitch) == key
                        GlassCard(
                            Modifier.clip(RoundedCornerShape(13.dp)).clickable { vm.applySlowPreset(key) },
                            corner = 13.dp,
                            glowBorder = if (active) Brush.linearGradient(listOf(glowA, glowB)) else null,
                        ) {
                            Text(
                                ava.music.ui.AppViewModel.SlowPresets.labelFa(key),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) glowA else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "سرعت: ${Format.persianDigits(String.format(java.util.Locale.US, "%.2f", speed))}× (بدون تغییر کوک)",
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.Slider(
                    value = speed,
                    onValueChange = { vm.setSpeed(it) },
                    valueRange = 0.5f..2f,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "کوک (Pitch): ${Format.persianDigits(String.format(java.util.Locale.US, "%.2f", pitch))}×",
                    style = MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.Slider(
                    value = pitch,
                    onValueChange = { vm.setPitch(it) },
                    valueRange = 0.5f..2f,
                )
            }
        }
    }
}

/** Two aurora glows orbiting slowly; brighter while playing. Draw-phase only. */
@Composable
private fun MovingGlows(a: Color, b: Color, playing: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "npGlow")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "p",
    )
    val energy by androidx.compose.animation.core.animateFloatAsState(
        if (playing) 1f else 0.55f, tween(1000), label = "e"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = phase.toDouble()
        val r = w * 0.9f
        val c1 = Offset(w * (0.8f + 0.2f * sin(p).toFloat()), h * (0.12f + 0.06f * cos(p * 0.7).toFloat()))
        val c2 = Offset(w * (0.15f + 0.15f * cos(p * 0.5).toFloat()), h * (0.65f + 0.12f * sin(p * 0.8).toFloat()))
        drawCircle(
            Brush.radialGradient(listOf(a.copy(alpha = 0.30f * energy), Color.Transparent), c1, r), r, c1
        )
        drawCircle(
            Brush.radialGradient(listOf(b.copy(alpha = 0.24f * energy), Color.Transparent), c2, r), r, c2
        )
    }
}

@Composable
private fun RotatingArtwork(song: Song?, playing: Boolean, glow: Color, modifier: Modifier = Modifier, coverRev: Int = 0) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(playing, song?.id) {
        if (playing) {
            while (true) {
                val target = angle.value + 360f
                angle.animateTo(target, tween(24000, easing = LinearEasing))
                angle.snapTo(angle.value % 360f)
            }
        }
    }
    Box(
        modifier
            .graphicsLayer { rotationZ = angle.value }
            .shadow(28.dp, CircleShape, ambientColor = glow, spotColor = glow)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        SongArtwork(song, Modifier.fillMaxSize(), corner = 200.dp, maxPx = 1024, coverRev = coverRev)
        // vinyl center hole
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(9.dp)
                .clip(CircleShape)
                .background(glow.copy(alpha = 0.9f))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, enabled: Boolean, glow: Color, glowB: Color, onSeek: (Long) -> Unit) {
    val extras = LocalAvaExtras.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val max = durationMs.coerceAtLeast(1L).toFloat()
    val value = (dragging ?: positionMs.toFloat()).coerceIn(0f, max)
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = value,
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { onSeek(it.toLong()) }; dragging = null },
            valueRange = 0f..max,
            enabled = enabled,
            thumb = {
                Box(
                    Modifier
                        .size(17.dp)
                        .shadow(9.dp, CircleShape, ambientColor = glow, spotColor = glow)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(glow, glowB)))
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            },
            track = {
                val fraction = if (max > 0) value / max else 0f
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(extras.border)) {
                    Box(
                        Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(glow, glowB)))
                    )
                }
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Format.duration(value.toLong()), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
            Text(Format.duration(durationMs), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
        }
    }
}

@Composable
private fun ControlsRow(vm: AppViewModel, playing: Boolean, shuffle: Boolean, repeatMode: Int, glow: Color, glowB: Color) {
    val extras = LocalAvaExtras.current
    val playInteraction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.setShuffle(!shuffle) }) {
            Icon(
                Icons.Rounded.Shuffle, "پخش تصادفی", Modifier.size(23.dp),
                tint = if (shuffle) glow else extras.textDim,
            )
        }
        IconButton(onClick = { vm.previous() }, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.SkipPrevious, "قبلی", Modifier.size(36.dp).rtlMirror())
        }
        Box(
            Modifier
                .pressScale(playInteraction)
                .size(74.dp)
                .shadow(22.dp, CircleShape, ambientColor = glow, spotColor = glow)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(glow, glowB)))
                .clickable(playInteraction, ripple()) { vm.togglePlayPause() },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (scaleIn(tween(220), initialScale = 0.72f) + fadeIn(tween(180))) togetherWith
                        (scaleOut(tween(150), targetScale = 0.72f) + fadeOut(tween(120)))
                },
                label = "playPauseMorph",
            ) { isPlaying ->
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (isPlaying) "توقف" else "پخش",
                    Modifier.size(40.dp),
                    tint = Color.White,
                )
            }
        }
        IconButton(onClick = { vm.next() }, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.SkipNext, "بعدی", Modifier.size(36.dp).rtlMirror())
        }
        IconButton(onClick = { vm.cycleRepeat() }) {
            Icon(
                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                "تکرار", Modifier.size(23.dp),
                tint = if (repeatMode != Player.REPEAT_MODE_OFF) glow else extras.textDim,
            )
        }
    }
}