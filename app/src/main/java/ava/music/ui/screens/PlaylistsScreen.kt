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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Playlist
import ava.music.ui.AppViewModel
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.components.SongArtwork
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

@Composable
fun PlaylistsScreen(vm: AppViewModel, bottomPadding: Dp, onOpen: (String) -> Unit, onPickCover: (Playlist) -> Unit = {}, onRemoveCover: (Playlist) -> Unit = {}) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val coverStore = (context.applicationContext as ava.music.App).coverStore
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }
    var createPinFor by remember { mutableStateOf<Playlist?>(null) }
    var unlockFor by remember { mutableStateOf<Playlist?>(null) }
    var showPinEntry by remember { mutableStateOf(false) }
    val unlocked by vm.lock.unlocked.collectAsStateWithLifecycle()
    val bioOn by vm.lock.biometricEnabled.collectAsStateWithLifecycle()
    val activity = context as androidx.fragment.app.FragmentActivity

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("فهرست‌ها", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { showCreate = true }) {
                Icon(Icons.Rounded.Add, "فهرست جدید", tint = MaterialTheme.colorScheme.primary)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "fav") {
                // Favorites: signature heart-gradient card
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    extras.gradientColors[1].copy(alpha = if (extras.isDark) 0.45f else 0.22f),
                                    extras.gradientColors[0].copy(alpha = if (extras.isDark) 0.45f else 0.22f),
                                )
                            )
                        )
                        .clickable { onOpen("fav") }
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        GradientIconBadge(
                            Icons.Rounded.Favorite, size = 56.dp, corner = 18.dp,
                            brush = Brush.linearGradient(listOf(extras.gradientColors[1], extras.gradientColors[0])),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("علاقه‌مندی‌ها", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${Format.count(favorites.size)} آهنگ",
                                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                            )
                        }
                    }
                }
            }
            items(playlists, key = { it.id }) { playlist ->
                var menu by remember { mutableStateOf(false) }
                val isLockedNow = playlist.locked && !unlocked
                val coverSongs = remember(playlist.songIds, songs) { vm.songsOf(playlist).take(4) }
                GlassCard(
                    Modifier.fillMaxWidth().clickable { onOpen(playlist.id.toString()) }.animateItem(),
                    corner = 24.dp,
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val customCover = remember(playlist.id, coverRev) { coverStore.playlistCoverUri(playlist.id) }
                        if (isLockedNow) {
                            GradientIconBadge(Icons.Rounded.Lock, size = 58.dp, corner = 17.dp)
                        } else if (customCover != null) {
                            coil.compose.AsyncImage(
                                model = customCover,
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(58.dp).clip(RoundedCornerShape(17.dp)),
                            )
                        } else {
                            PlaylistCollage(coverSongs, Modifier.size(58.dp), coverRev)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(playlist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (isLockedNow) "خصوصی — قفل" else "${Format.count(playlist.songIds.size)} آهنگ",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isLockedNow) MaterialTheme.colorScheme.primary else extras.textDim,
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Rounded.MoreVert, "گزینه‌ها", Modifier.size(20.dp), tint = extras.textDim)
                            }
                            DropdownMenu(
                                expanded = menu,
                                onDismissRequest = { menu = false },
                                containerColor = extras.bg2,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (coverStore.hasPlaylistCover(playlist.id)) "تغییر عکس کاور" else "انتخاب عکس کاور", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) },
                                    onClick = { onPickCover(playlist); menu = false },
                                )
                                if (coverStore.hasPlaylistCover(playlist.id)) {
                                    DropdownMenuItem(
                                        text = { Text("حذف عکس کاور", color = MaterialTheme.colorScheme.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.HideImage, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) },
                                        onClick = { onRemoveCover(playlist); menu = false },
                                    )
                                }
                                if (!playlist.locked) {
                                    DropdownMenuItem(
                                        text = { Text("قفل کردن فهرست (خصوصی)", color = MaterialTheme.colorScheme.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.Lock, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) },
                                        onClick = {
                                            menu = false
                                            if (!vm.lock.hasPin()) createPinFor = playlist
                                            else { vm.setPlaylistLocked(playlist.id, true); vm.notify("فهرست خصوصی شد") }
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("برداشتن قفل فهرست", color = MaterialTheme.colorScheme.onSurface) },
                                        leadingIcon = { Icon(Icons.Rounded.LockOpen, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) },
                                        onClick = {
                                            menu = false
                                            if (unlocked) { vm.setPlaylistLocked(playlist.id, false); vm.notify("قفل برداشته شد") }
                                            else unlockFor = playlist
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("تغییر نام", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) },
                                    onClick = { renameTarget = playlist; menu = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("حذف فهرست", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.error) },
                                    onClick = { deleteTarget = playlist; menu = false },
                                )
                            }
                        }
                    }
                }
            }
            if (playlists.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        "فهرست پخش بساز",
                        "آهنگ‌های موردعلاقه‌ات را در فهرست‌های دلخواه دسته‌بندی کن.",
                        actionText = "ساخت فهرست",
                        onAction = { showCreate = true },
                    )
                }
            }
            item(key = "pad") { Spacer(Modifier.height(bottomPadding)) }
        }
    }

    if (showCreate) {
        PlaylistNameSheet(
            title = "فهرست جدید",
            initial = "",
            confirmLabel = "ساخت فهرست",
            onConfirm = { name ->
                if (vm.library.createPlaylist(name) != null) vm.notify("فهرست ساخته شد")
                showCreate = false
            },
            onDismiss = { showCreate = false },
        )
    }
    renameTarget?.let { target ->
        PlaylistNameSheet(
            title = "تغییر نام فهرست",
            initial = target.name,
            confirmLabel = "ذخیره",
            onConfirm = { name -> vm.library.renamePlaylist(target.id, name); renameTarget = null },
            onDismiss = { renameTarget = null },
        )
    }
    deleteTarget?.let { target ->
        AvaDialog(
            onDismiss = { deleteTarget = null },
            title = "حذف فهرست",
            confirmText = "حذف",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = { vm.library.deletePlaylist(target.id); deleteTarget = null; vm.notify("فهرست حذف شد") },
            dismissText = "انصراف",
        ) {
            Text("«${target.name}» حذف شود؟ آهنگ‌ها از دستگاه پاک نمی‌شوند.")
        }
    }
    createPinFor?.let { target ->
        ava.music.ui.components.PinCreateDialog(vm, onCreated = {
            vm.setPlaylistLocked(target.id, true)
            vm.notify("فهرست خصوصی شد")
            createPinFor = null
        }, onDismiss = { createPinFor = null })
    }
    unlockFor?.let { target ->
        if (bioOn && ava.music.ui.components.canUseBiometric(activity)) {
            androidx.compose.runtime.LaunchedEffect(target.id) {
                ava.music.ui.components.biometricUnlock(
                    activity,
                    onSuccess = { vm.lock.unlock(); vm.setPlaylistLocked(target.id, false); vm.notify("قفل برداشته شد"); unlockFor = null },
                    onUsePin = { showPinEntry = true },
                )
            }
        } else {
            androidx.compose.runtime.LaunchedEffect(target.id) { showPinEntry = true }
        }
    }
    if (showPinEntry) {
        ava.music.ui.components.PinEntryDialog(vm, onUnlocked = {
            showPinEntry = false
            unlockFor?.let { vm.setPlaylistLocked(it.id, false); vm.notify("قفل برداشته شد") }
            unlockFor = null
        }, onDismiss = { showPinEntry = false; unlockFor = null })
    }
}

/** 2×2 artwork collage for playlist cards; gradient badge when empty. */
@Composable
private fun PlaylistCollage(songs: List<ava.music.data.Song>, modifier: Modifier = Modifier, coverRev: Int = 0) {
    if (songs.isEmpty()) {
        GradientIconBadge(Icons.AutoMirrored.Rounded.QueueMusic, modifier, size = 58.dp, corner = 17.dp)
        return
    }
    Box(modifier.clip(RoundedCornerShape(17.dp))) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                SongArtwork(songs.getOrNull(0), Modifier.weight(1f).fillMaxSize(), corner = 0.dp, maxPx = 96, coverRev = coverRev)
                SongArtwork(songs.getOrNull(1) ?: songs.getOrNull(0), Modifier.weight(1f).fillMaxSize(), corner = 0.dp, maxPx = 96, coverRev = coverRev)
            }
            Row(Modifier.weight(1f)) {
                SongArtwork(songs.getOrNull(2) ?: songs.getOrNull(0), Modifier.weight(1f).fillMaxSize(), corner = 0.dp, maxPx = 96, coverRev = coverRev)
                SongArtwork(songs.getOrNull(3) ?: songs.getOrNull(1) ?: songs.getOrNull(0), Modifier.weight(1f).fillMaxSize(), corner = 0.dp, maxPx = 96, coverRev = coverRev)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistNameSheet(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val extras = LocalAvaExtras.current
    var name by remember { mutableStateOf(initial) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = extras.bg2,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientIconBadge(Icons.AutoMirrored.Rounded.QueueMusic, size = 42.dp, corner = 14.dp)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("نام فهرست", color = extras.textDim) },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(18.dp))
            GradientButton(
                confirmLabel,
                { if (name.isNotBlank()) onConfirm(name) },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Add,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}