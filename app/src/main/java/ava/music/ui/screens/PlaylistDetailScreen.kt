package ava.music.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.components.SongRow
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

/** Shows either the favorites collection ("fav") or a playlist by id. */
@Composable
fun PlaylistDetailScreen(
    vm: AppViewModel,
    playlistKey: String,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onMore: (Song, removeFromThis: (() -> Unit)?) -> Unit,
    onPickCover: () -> Unit = {},
    onRemoveCover: () -> Unit = {},
) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playerUi by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val coverStore = (context.applicationContext as ava.music.App).coverStore

    val isFav = playlistKey == "fav"
    val playlist = if (isFav) null else playlists.find { it.id.toString() == playlistKey }
    val unlocked by vm.lock.unlocked.collectAsStateWithLifecycle()
    val gated = playlist != null && playlist.locked && !unlocked
    val list: List<Song> = when {
        gated -> emptyList()
        isFav -> songs.filter { it.id in favorites }
        playlist != null -> vm.songsOf(playlist)
        else -> emptyList()
    }
    val title = if (isFav) "علاقه‌مندی‌ها" else playlist?.name ?: "فهرست"

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 22.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت")
            }
            if (isFav) {
                GradientIconBadge(Icons.Rounded.Favorite, size = 44.dp, corner = 15.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (gated) "خصوصی — قفل" else "${Format.count(list.size)} آهنگ",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
            }
            if (!isFav && playlist != null) {
                var coverMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { coverMenu = true }) {
                        Icon(Icons.Rounded.Image, "عکس کاور فهرست", tint = extras.textDim)
                    }
                    DropdownMenu(
                        expanded = coverMenu,
                        onDismissRequest = { coverMenu = false },
                        containerColor = extras.bg2,
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (coverStore.hasPlaylistCover(playlist.id)) "تغییر عکس کاور" else "انتخاب عکس کاور", color = MaterialTheme.colorScheme.onSurface) },
                            onClick = { coverMenu = false; onPickCover() },
                        )
                        if (coverStore.hasPlaylistCover(playlist.id)) {
                            DropdownMenuItem(
                                text = { Text("حذف عکس کاور", color = MaterialTheme.colorScheme.onSurface) },
                                onClick = { coverMenu = false; onRemoveCover() },
                            )
                        }
                    }
                }
            }
        }
        if (gated) {
            ava.music.ui.components.LockGate(
                vm = vm,
                activity = context as androidx.fragment.app.FragmentActivity,
                onUnlocked = {},
            )
            return@Column
        }
        // Custom playlist cover banner (or collage of the first songs)
        if (!isFav && playlist != null) {
            val customCover = remember(playlist.id, coverRev) { coverStore.playlistCoverUri(playlist.id) }
            if (customCover != null) {
                coil.compose.AsyncImage(
                    model = customCover,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
                        .height(150.dp).clip(RoundedCornerShape(22.dp)),
                )
            }
        }
        if (list.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                GradientButton("پخش همه", { vm.playSongs(list, 0) }, icon = Icons.Rounded.PlayArrow)
                Spacer(Modifier.width(10.dp))
                GradientButton("پخش تصادفی", { vm.playSongs(list, list.indices.random(), shuffle = true) }, icon = Icons.Rounded.Shuffle)
            }
        }
        if (list.isEmpty()) {
            EmptyState(
                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.MusicOff,
                if (isFav) "هنوز آهنگی نشان نکرده‌ای" else "این فهرست خالی است",
                if (isFav) "روی قلب کنار هر آهنگ بزن تا اینجا اضافه شود."
                else "از منوی کنار هر آهنگ، آن را به این فهرست اضافه کن.",
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = bottomPadding),
            ) {
                itemsIndexed(list, key = { _, s -> s.id }) { index, song ->
                    SongRow(
                        song = song,
                        isCurrent = playerUi.mediaId == song.id.toString(),
                        isPlaying = playerUi.isPlaying,
                        glowColor = artColors.primary,
                        onClick = { vm.playSongs(list, index) },
                        onMore = {
                            onMore(song) {
                                if (isFav) vm.library.toggleFavorite(song.id)
                                else playlist?.let { vm.library.removeFromPlaylist(it.id, song.id) }
                            }
                        },
                        coverRev = coverRev,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}