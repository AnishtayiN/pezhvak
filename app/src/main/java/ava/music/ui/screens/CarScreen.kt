package ava.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.ui.AppViewModel
import ava.music.ui.components.pressScale
import ava.music.ui.components.rtlMirror
import ava.music.ui.theme.LocalAvaExtras

/** Car mode: giant glowing buttons, minimal text, zero fiddly controls. */
@Composable
fun CarScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val song = vm.currentSong
    val isFav = song != null && song.id in favorites
    val playInteraction = remember { MutableInteractionSource() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.Close, "خروج از حالت خودرو", Modifier.size(36.dp))
            }
            Text(
                "حالت خودرو", style = MaterialTheme.typography.titleLarge,
                color = extras.textDim, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.shuffleAll() }, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.Shuffle, "پخش تصادفی", Modifier.size(34.dp), tint = artColors.primary)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            song?.title ?: ui.title.ifEmpty { "آهنگی انتخاب نشده" },
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            song?.artist ?: ui.artist,
            style = MaterialTheme.typography.titleLarge, color = extras.textDim,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.previous() }, modifier = Modifier.size(110.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "قبلی", Modifier.size(84.dp).rtlMirror())
            }
            Box(
                Modifier
                    .pressScale(playInteraction)
                    .size(170.dp)
                    .shadow(34.dp, CircleShape, ambientColor = artColors.primary, spotColor = artColors.primary)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(artColors.primary, artColors.secondary)))
                    .clickable(playInteraction, ripple()) { vm.togglePlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (ui.isPlaying) "توقف" else "پخش",
                    Modifier.size(96.dp), tint = Color.White,
                )
            }
            IconButton(onClick = { vm.next() }, modifier = Modifier.size(110.dp)) {
                Icon(Icons.Rounded.SkipNext, "بعدی", Modifier.size(84.dp).rtlMirror())
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { song?.let { vm.library.toggleFavorite(it.id) } }, modifier = Modifier.size(84.dp)) {
            Icon(
                if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                "علاقه‌مندی", Modifier.size(52.dp),
                tint = if (isFav) MaterialTheme.colorScheme.secondary else extras.textDim,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}