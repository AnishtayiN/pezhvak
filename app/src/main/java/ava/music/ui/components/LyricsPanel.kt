package ava.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.LrcParser
import ava.music.data.LyricLine
import ava.music.data.Lyrics
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import kotlinx.coroutines.launch

private enum class LyricsMode { VIEW, EDIT, SYNC }

/**
 * Karaoke lyrics sheet: synced lines highlight and auto-scroll with playback,
 * tap a line to seek. Users can paste/edit lyrics and optionally tap-sync
 * timing while the song plays. Saved in the app only.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(vm: AppViewModel, song: Song, onDismiss: () -> Unit) {
    val extras = LocalAvaExtras.current
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    var reloadKey by remember { mutableStateOf(0) }
    val lyrics by produceState(Lyrics.EMPTY, song.id, reloadKey) {
        value = vm.loadLyrics(song)
    }
    var mode by remember { mutableStateOf(LyricsMode.VIEW) }
    var editText by remember { mutableStateOf("") }
    val syncTimes = remember(song.id) { mutableStateMapOf<Int, Long>() }
    val listState = rememberLazyListState()

    val activeIndex = remember(lyrics, ui.positionMs) { LrcParser.activeIndex(lyrics, ui.positionMs) }
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && mode == LyricsMode.VIEW) {
            listState.animateScrollToItem(activeIndex.coerceAtLeast(0), scrollOffset = -160)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = extras.bg2,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.fillMaxHeight(0.94f).navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradientIconBadge(Icons.Rounded.MusicNote, size = 38.dp, corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("متن آهنگ", style = MaterialTheme.typography.titleMedium)
                        if (lyrics.online) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.clip(RoundedCornerShape(8.dp))
                                    .background(artColors.primary.copy(alpha = 0.18f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text("متن آنلاین", style = MaterialTheme.typography.labelSmall, color = artColors.primary)
                            }
                        }
                    }
                    Text(
                        song.title, style = MaterialTheme.typography.bodySmall,
                        color = extras.textDim, maxLines = 1,
                    )
                }
                if (mode == LyricsMode.VIEW && lyrics.synced) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(context, ava.music.LockLyricsActivity::class.java))
                        }
                    }) {
                        Icon(Icons.Rounded.Fullscreen, "نمایش تمام‌صفحه / صفحه قفل", Modifier.size(23.dp), tint = extras.textDim)
                    }
                }
                if (mode == LyricsMode.VIEW) {
                    IconButton(onClick = {
                        editText = if (lyrics.synced) LrcParser.serialize(lyrics)
                        else lyrics.lines.joinToString("\n") { it.text }
                        mode = LyricsMode.EDIT
                    }) { Icon(Icons.Rounded.Edit, "ویرایش متن", Modifier.size(21.dp), tint = artColors.primary) }
                    if (lyrics.lines.isNotEmpty()) {
                        IconButton(onClick = { syncTimes.clear(); mode = LyricsMode.SYNC }) {
                            Icon(Icons.Rounded.Timer, "زمان‌بندی دستی", Modifier.size(21.dp), tint = extras.textDim)
                        }
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "بستن", Modifier.size(22.dp)) }
            }
            Spacer(Modifier.height(8.dp))

            when (mode) {
                LyricsMode.VIEW -> {
                    if (lyrics.lines.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                EmptyState(
                                    Icons.Rounded.MusicNote,
                                    "متنی پیدا نشد",
                                    "متن محلی یا آنلاین پیدا نشد. دوباره آنلاین جست‌وجو کنید یا خودتان متن را اضافه کنید.",
                                    actionText = "افزودن متن",
                                    onAction = { editText = ""; mode = LyricsMode.EDIT },
                                )
                                Spacer(Modifier.height(10.dp))
                                val scope = androidx.compose.runtime.rememberCoroutineScope()
                                var searching by remember { mutableStateOf(false) }
                                androidx.compose.material3.TextButton(onClick = {
                                    if (!searching) {
                                        searching = true
                                        scope.launch {
                                            val l = vm.retryOnlineLyrics(song)
                                            searching = false
                                            if (l != null) { reloadKey++; vm.notify("متن آنلاین پیدا شد") }
                                            else vm.notify("متن آنلاین هم پیدا نشد")
                                        }
                                    }
                                }) {
                                    Text(
                                        if (searching) "در حال جست‌وجوی آنلاین…" else "جست‌وجوی آنلاین دوباره",
                                        color = artColors.primary,
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(lyrics.lines) { i, line ->
                                val active = i == activeIndex
                                Text(
                                    line.text.ifEmpty { "♪" },
                                    modifier = Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = line.timeMs >= 0) { vm.seekTo(line.timeMs) }
                                        .padding(vertical = 4.dp, horizontal = 8.dp),
                                    textAlign = TextAlign.Center,
                                    fontSize = if (active) 22.sp else 17.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) artColors.primary
                                    else if (line.timeMs >= 0 && i < activeIndex) extras.textDim
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                )
                            }
                        }
                    }
                }

                LyricsMode.EDIT -> {
                    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                        Text(
                            "متن را بچسبانید یا بنویسید. برای هم‌زمانی، زمان‌ها را به شکل [01:23.45] اول هر خط بیاورید.",
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = editText,
                            onValueChange = { editText = it },
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            textStyle = MaterialTheme.typography.bodyLarge,
                            shape = RoundedCornerShape(16.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { mode = LyricsMode.VIEW }) { Text("انصراف", color = extras.textDim) }
                            GradientButton("ذخیره متن", onClick = {
                                vm.saveUserLyrics(song.id, editText)
                                reloadKey++
                                mode = LyricsMode.VIEW
                            })
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }

                LyricsMode.SYNC -> {
                    Column(Modifier.fillMaxSize()) {
                        Text(
                            "آهنگ در حال پخش است؛ درست وقتی هر خط خوانده می‌شود، روی همان خط بزنید تا زمانش ثبت شود.",
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "زمان فعلی: ${Format.duration(ui.positionMs)}",
                            style = MaterialTheme.typography.labelMedium, color = artColors.primary,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(lyrics.lines) { i, line ->
                                val t = syncTimes[i]
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .clickable { syncTimes[i] = ui.positionMs }
                                        .padding(vertical = 8.dp, horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        line.text,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (t != null) artColors.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (t != null) {
                                        Text(Format.duration(t), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { mode = LyricsMode.VIEW }) { Text("انصراف", color = extras.textDim) }
                            GradientButton("ذخیره زمان‌بندی", onClick = {
                                val newLines = lyrics.lines.mapIndexed { i, line ->
                                    LyricLine(syncTimes[i] ?: line.timeMs, line.text)
                                }
                                vm.saveUserLyrics(song.id, LrcParser.serialize(Lyrics(newLines)))
                                reloadKey++
                                mode = LyricsMode.VIEW
                            })
                        }
                    }
                }
            }
        }
    }
}