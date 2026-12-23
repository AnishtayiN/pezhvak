package ava.music.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ava.music.data.Playlist
import ava.music.data.Song
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongOptionsSheet(
    song: Song,
    isFavorite: Boolean,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (Playlist) -> Unit,
    onCreatePlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    hasCustomCover: Boolean = false,
    coverRev: Int = 0,
    onPlayNext: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onPickCover: () -> Unit = {},
    onRemoveCover: () -> Unit = {},
    onLyrics: () -> Unit = {},
    onEditTags: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    onRingtone: () -> Unit = {},
) {
    val extras = LocalAvaExtras.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = extras.bg2,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                SongArtwork(song, Modifier.size(54.dp), corner = 15.dp, maxPx = 128, coverRev = coverRev)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${song.artist} • ${Format.duration(song.durationMs)}",
                        style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SheetAction(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (isFavorite) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                tint = if (isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            ) { onToggleFavorite() }
            SheetAction(Icons.Rounded.SkipNext, "پخش بعدی", MaterialTheme.colorScheme.onSurface) { onPlayNext() }
            SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "افزودن به صف پخش", MaterialTheme.colorScheme.onSurface) { onAddToQueue() }
            SheetAction(Icons.Rounded.Image, if (hasCustomCover) "تغییر عکس کاور" else "انتخاب عکس کاور", MaterialTheme.colorScheme.onSurface) { onPickCover() }
            if (hasCustomCover) {
                SheetAction(Icons.Rounded.HideImage, "حذف عکس کاور (بازگشت به کاور اصلی)", MaterialTheme.colorScheme.onSurface) { onRemoveCover() }
            }
            SheetAction(Icons.Rounded.MusicNote, "متن آهنگ", MaterialTheme.colorScheme.onSurface) { onLyrics() }
            SheetAction(Icons.Rounded.Edit, "ویرایش اطلاعات (در برنامه)", MaterialTheme.colorScheme.onSurface) { onEditTags() }
            SheetAction(Icons.Rounded.Mic, "صفحه خواننده", MaterialTheme.colorScheme.onSurface) { onOpenArtist() }
            SheetAction(Icons.Rounded.Album, "صفحه آلبوم", MaterialTheme.colorScheme.onSurface) { onOpenAlbum() }
            SheetAction(Icons.Rounded.Phone, "ساخت زنگ از این آهنگ", MaterialTheme.colorScheme.onSurface) { onRingtone() }
            if (onRemoveFromPlaylist != null) {
                SheetAction(Icons.Rounded.PlaylistRemove, "حذف از این فهرست", MaterialTheme.colorScheme.onSurface) {
                    onRemoveFromPlaylist()
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "افزودن به فهرست پخش",
                style = MaterialTheme.typography.labelMedium,
                color = extras.textDim,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
            )
            playlists.forEach { playlist ->
                SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, playlist.name, MaterialTheme.colorScheme.onSurface) {
                    onAddToPlaylist(playlist)
                }
            }
            SheetAction(Icons.Rounded.Add, "فهرست جدید…", MaterialTheme.colorScheme.primary) { onCreatePlaylist() }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}