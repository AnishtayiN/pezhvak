package ava.music.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.SmartPlaylists
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.components.SongArtwork
import ava.music.ui.components.SongRow
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

@Composable
private fun BrowseHeader(title: String, subtitle: String, onBack: () -> Unit) {
    val extras = LocalAvaExtras.current
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 22.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extras.textDim)
        }
    }
}

@Composable
private fun PlayAllRow(vm: AppViewModel, songs: List<Song>) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        GradientButton("پخش همه", { vm.playSongs(songs, 0) }, icon = Icons.Rounded.PlayArrow)
        Spacer(Modifier.width(10.dp))
        GradientButton("پخش تصادفی", { vm.playSongs(songs, 0, shuffle = true) }, icon = Icons.Rounded.Shuffle)
    }
}

@Composable
private fun SongList(
    vm: AppViewModel, songs: List<Song>, bottomPadding: Dp,
    onMore: (Song) -> Unit, emptyTitle: String, emptyText: String,
) {
    val playerUi by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    if (songs.isEmpty()) {
        EmptyState(Icons.AutoMirrored.Rounded.QueueMusic, emptyTitle, emptyText)
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = bottomPadding),
    ) {
        itemsIndexed(songs, key = { _, s -> s.id }) { index, song ->
            SongRow(
                song = song,
                isCurrent = playerUi.mediaId == song.id.toString(),
                isPlaying = playerUi.isPlaying,
                glowColor = artColors.primary,
                onClick = { vm.playSongs(songs, index) },
                onMore = { onMore(song) },
                coverRev = coverRev,
                modifier = Modifier.animateItem(),
            )
        }
    }
}

// ---------- Artists ----------

@Composable
fun ArtistsScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val artists by vm.artists.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    Column(Modifier.fillMaxSize()) {
        BrowseHeader("خواننده‌ها", "${Format.count(artists.size)} خواننده", onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp, ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(artists, key = { _, a -> a.name }) { index, artist ->
                GlassCard(Modifier.fillMaxWidth().clickable { onOpen(index) }, corner = 20.dp) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        GradientIconBadge(Icons.Rounded.Mic, size = 46.dp, corner = 15.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(artist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Format.count(artist.count)} آهنگ", style = MaterialTheme.typography.bodySmall, color = extras.textDim)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(bottomPadding)) }
        }
    }
}

@Composable
fun ArtistDetailScreen(vm: AppViewModel, artistIndex: Int, bottomPadding: Dp, onBack: () -> Unit, onMore: (Song) -> Unit) {
    val artists by vm.artists.collectAsStateWithLifecycle()
    val artist = artists.getOrNull(artistIndex)
    val songs = artist?.let { vm.songsOfArtist(it.name) } ?: emptyList()
    Column(Modifier.fillMaxSize()) {
        BrowseHeader(artist?.name ?: "خواننده", "${Format.count(songs.size)} آهنگ", onBack)
        if (songs.isNotEmpty()) {
            CollageHeader(vm, songs.take(4))
            PlayAllRow(vm, songs)
        }
        SongList(vm, songs, bottomPadding, onMore, "آهنگی نیست", "برای این خواننده آهنگی پیدا نشد.")
    }
}

// ---------- Albums ----------

@Composable
fun AlbumsScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val albums by vm.albums.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    Column(Modifier.fillMaxSize()) {
        BrowseHeader("آلبوم‌ها", "${Format.count(albums.size)} آلبوم", onBack)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.albumId }) { album ->
                Column(Modifier.clip(RoundedCornerShape(18.dp)).clickable { onOpen(album.albumId) }) {
                    val firstSong = vm.songsOfAlbum(album.albumId).firstOrNull()
                    SongArtwork(firstSong, Modifier.fillMaxWidth().height(150.dp), corner = 18.dp, maxPx = 300, coverRev = coverRev)
                    Spacer(Modifier.height(6.dp))
                    Text(album.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${album.artist} • ${Format.count(album.count)} آهنگ", style = MaterialTheme.typography.labelSmall, color = extras.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun AlbumDetailScreen(vm: AppViewModel, albumId: Long, bottomPadding: Dp, onBack: () -> Unit, onMore: (Song) -> Unit) {
    val songs = vm.songsOfAlbum(albumId)
    Column(Modifier.fillMaxSize()) {
        BrowseHeader(songs.firstOrNull()?.album ?: "آلبوم", "${Format.count(songs.size)} آهنگ", onBack)
        if (songs.isNotEmpty()) {
            CollageHeader(vm, songs.take(4))
            PlayAllRow(vm, songs)
        }
        SongList(vm, songs, bottomPadding, onMore, "آهنگی نیست", "برای این آلبوم آهنگی پیدا نشد.")
    }
}

/** 2×2 artwork collage header for artist/album pages. */
@Composable
private fun CollageHeader(vm: AppViewModel, songs: List<Song>) {
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
    ) {
        Row(Modifier.fillMaxWidth().height(140.dp)) {
            Column(Modifier.weight(1f).fillMaxSize()) {
                SongArtwork(songs.getOrNull(0), Modifier.weight(1f).fillMaxWidth(), corner = 0.dp, maxPx = 200, coverRev = coverRev)
                SongArtwork(songs.getOrNull(2) ?: songs.getOrNull(0), Modifier.weight(1f).fillMaxWidth(), corner = 0.dp, maxPx = 200, coverRev = coverRev)
            }
            Column(Modifier.weight(1f).fillMaxSize()) {
                SongArtwork(songs.getOrNull(1) ?: songs.getOrNull(0), Modifier.weight(1f).fillMaxWidth(), corner = 0.dp, maxPx = 200, coverRev = coverRev)
                SongArtwork(songs.getOrNull(3) ?: songs.getOrNull(1) ?: songs.getOrNull(0), Modifier.weight(1f).fillMaxWidth(), corner = 0.dp, maxPx = 200, coverRev = coverRev)
            }
        }
    }
}

// ---------- Folders ----------

@Composable
fun FoldersScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    Column(Modifier.fillMaxSize()) {
        BrowseHeader("پوشه‌ها", "${Format.count(folders.size)} پوشه", onBack)
        if (folders.isEmpty()) {
            EmptyState(Icons.Rounded.Folder, "پوشه‌ای پیدا نشد", "مسیر فایل‌ها روی این دستگاه در دسترس نیست.")
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(folders, key = { _, f -> f.path }) { index, folder ->
                    GlassCard(Modifier.fillMaxWidth().clickable { onOpen(index) }, corner = 20.dp) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            GradientIconBadge(Icons.Rounded.Folder, size = 46.dp, corner = 15.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    folder.path.substringAfterLast('/').ifEmpty { folder.path },
                                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    folder.path, style = MaterialTheme.typography.labelSmall,
                                    color = extras.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text("${Format.count(folder.count)}", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                        }
                    }
                }
                item { Spacer(Modifier.height(bottomPadding)) }
            }
        }
    }
}

@Composable
fun FolderDetailScreen(vm: AppViewModel, folderIndex: Int, bottomPadding: Dp, onBack: () -> Unit, onMore: (Song) -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val folder = folders.getOrNull(folderIndex)
    val songs = folder?.let { vm.songsOfFolder(it.path) } ?: emptyList()
    Column(Modifier.fillMaxSize()) {
        BrowseHeader(
            folder?.path?.substringAfterLast('/') ?: "پوشه",
            "${Format.count(songs.size)} آهنگ", onBack,
        )
        if (songs.isNotEmpty()) PlayAllRow(vm, songs)
        SongList(vm, songs, bottomPadding, onMore, "آهنگی نیست", "در این پوشه آهنگی پیدا نشد.")
    }
}

// ---------- Smart playlists ----------

@Composable
fun SmartScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val plays by vm.stats.plays.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val keys = listOf(
        SmartPlaylists.MOST_PLAYED, SmartPlaylists.NEWEST, SmartPlaylists.FORGOTTEN,
        SmartPlaylists.SHORT, SmartPlaylists.LONG,
    )
    Column(Modifier.fillMaxSize()) {
        BrowseHeader("فهرست‌های هوشمند", "ساخته‌شده از عادت‌های شنیدن شما", onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(keys) { key ->
                val count = SmartPlaylists.compute(key, songs, plays).size
                GlassCard(Modifier.fillMaxWidth().clickable { onOpen(key) }, corner = 22.dp) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(17.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            extras.gradientColors[0].copy(alpha = 0.55f),
                                            extras.gradientColors[1].copy(alpha = 0.55f),
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(SmartPlaylists.labelFa(key), style = MaterialTheme.typography.titleMedium)
                            Text("${Format.count(count)} آهنگ", style = MaterialTheme.typography.bodySmall, color = extras.textDim)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(bottomPadding)) }
        }
    }
}

@Composable
fun SmartDetailScreen(vm: AppViewModel, key: String, bottomPadding: Dp, onBack: () -> Unit, onMore: (Song) -> Unit) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val plays by vm.stats.plays.collectAsStateWithLifecycle()
    val list = SmartPlaylists.compute(key, songs, plays)
    Column(Modifier.fillMaxSize()) {
        BrowseHeader(SmartPlaylists.labelFa(key), "${Format.count(list.size)} آهنگ", onBack)
        if (list.isNotEmpty()) PlayAllRow(vm, list)
        SongList(vm, list, bottomPadding, onMore, "خالی است", "هنوز داده‌ای برای این فهرست جمع نشده است.")
    }
}