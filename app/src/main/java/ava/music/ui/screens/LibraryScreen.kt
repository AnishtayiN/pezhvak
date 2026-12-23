package ava.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Song
import ava.music.data.SortOrder
import ava.music.ui.AppViewModel
import ava.music.ui.LibraryState
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GlassCard
import ava.music.ui.components.LoadingState
import ava.music.ui.components.PezhvakLogo
import ava.music.ui.components.SongArtwork
import ava.music.ui.components.SongRow
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    vm: AppViewModel,
    bottomPadding: Dp,
    onMore: (Song) -> Unit,
    onOpenFavorites: () -> Unit,
    onBrowse: (String) -> Unit = {},
) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val state by vm.libraryState.collectAsStateWithLifecycle()
    val playerUi by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val recent by vm.recentSongs.collectAsStateWithLifecycle()
    val sort by vm.settings.sort.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val listState = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        when {
            state is LibraryState.Scanning && songs.isEmpty() ->
                LoadingState("در حال خواندن کتابخانه موسیقی…")
            state is LibraryState.Error ->
                EmptyState(
                    Icons.Rounded.LibraryMusic,
                    "مشکلی پیش آمد",
                    (state as LibraryState.Error).messageFa,
                    actionText = "تلاش دوباره",
                    onAction = { vm.rescan() },
                )
            state is LibraryState.Empty ->
                EmptyState(
                    Icons.Rounded.LibraryMusic,
                    "هنوز آهنگی پیدا نشد",
                    "فایل‌های موسیقی (MP3، FLAC، WAV، OGG، M4A) را روی دستگاه کپی کنید و دوباره تلاش کنید.",
                    actionText = "جست‌وجوی دوباره",
                    onAction = { vm.rescan() },
                )
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                ) {
                    item(key = "header", contentType = "header") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PezhvakLogo(size = 48.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "پژواک",
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        brush = Brush.linearGradient(extras.gradientColors)
                                    ),
                                )
                                Text(
                                    "${Format.count(songs.size)} آهنگ روی دستگاه",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.textDim,
                                )
                            }
                            Box {
                                IconButton(onClick = { sortMenu = true }) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, "مرتب‌سازی", tint = extras.textDim)
                                }
                                DropdownMenu(
                                    expanded = sortMenu,
                                    onDismissRequest = { sortMenu = false },
                                    containerColor = extras.bg2,
                                ) {
                                    SortOrder.entries.forEach { order ->
                                        DropdownMenuItem(
                                            text = { Text(order.labelFa, color = MaterialTheme.colorScheme.onSurface) },
                                            leadingIcon = {
                                                if (order == sort) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                                            },
                                            onClick = { vm.settings.setSort(order); sortMenu = false },
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { vm.rescan() }) {
                                Icon(Icons.Rounded.Refresh, "به‌روزرسانی", tint = extras.textDim)
                            }
                        }
                    }
                    item(key = "chips", contentType = "chips") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickChip(Icons.Rounded.Shuffle, "پخش تصادفی", Modifier.weight(1f)) { vm.shuffleAll() }
                            QuickChip(Icons.Rounded.Favorite, "علاقه‌مندی‌ها", Modifier.weight(1f)) { onOpenFavorites() }
                            QuickChip(Icons.Rounded.NewReleases, "تازه‌ها", Modifier.weight(1f)) {
                                vm.settings.setSort(SortOrder.DATE_ADDED)
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        }
                    }
                    item(key = "browse", contentType = "chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            item { BrowseChip(Icons.Rounded.Mic, "خواننده‌ها") { onBrowse("artists") } }
                            item { BrowseChip(Icons.Rounded.Album, "آلبوم‌ها") { onBrowse("albums") } }
                            item { BrowseChip(Icons.Rounded.Folder, "پوشه‌ها") { onBrowse("folders") } }
                            item { BrowseChip(Icons.AutoMirrored.Rounded.QueueMusic, "هوشمند") { onBrowse("smart") } }
                            item { BrowseChip(Icons.Rounded.BarChart, "آمار") { onBrowse("stats") } }
                        }
                    }
                    if (recent.isNotEmpty()) {
                        item(key = "recent", contentType = "recent") {
                            Column {
                                Row(
                                    Modifier.padding(start = 20.dp, top = 10.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.History, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(7.dp))
                                    Text("اخیراً پخش‌شده", style = MaterialTheme.typography.titleMedium)
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(recent, key = { _, s -> "r${s.id}" }) { _, song ->
                                        Column(
                                            Modifier.width(108.dp).clip(RoundedCornerShape(18.dp))
                                                .clickable { vm.playSong(song) }
                                        ) {
                                            SongArtwork(
                                                song,
                                                Modifier.size(108.dp)
                                                    .shadow(10.dp, RoundedCornerShape(20.dp), ambientColor = extras.gradientColors[0], spotColor = extras.gradientColors[1]),
                                                corner = 20.dp,
                                                maxPx = 256,
                                                coverRev = coverRev,
                                            )
                                            Spacer(Modifier.height(7.dp))
                                            Text(
                                                song.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                song.artist,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = extras.textDim,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                            }
                        }
                    }
                    item(key = "allLabel", contentType = "label") {
                        Text(
                            "همه آهنگ‌ها",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 20.dp, top = 2.dp, bottom = 6.dp),
                        )
                    }
                    itemsIndexed(songs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { index, song ->
                        val alpha = remember(song.id) { Animatable(0f) }
                        LaunchedEffect(song.id) {
                            alpha.animateTo(1f, tween(320, delayMillis = (index.coerceAtMost(8)) * 28))
                        }
                        Box(
                            Modifier.padding(horizontal = 10.dp)
                                .graphicsLayer { this.alpha = alpha.value }
                                .animateItem()
                        ) {
                            SongRow(
                                song = song,
                                isCurrent = playerUi.mediaId == song.id.toString(),
                                isPlaying = playerUi.isPlaying,
                                glowColor = artColors.primary,
                                onClick = { vm.playSongs(songs, index) },
                                onMore = { onMore(song) },
                                coverRev = coverRev,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    GlassCard(Modifier.clip(RoundedCornerShape(17.dp)).clickable { onClick() }, corner = 17.dp) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun QuickChip(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val extras = LocalAvaExtras.current
    GlassCard(modifier.clip(RoundedCornerShape(17.dp)).clickable { onClick() }, corner = 17.dp) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}