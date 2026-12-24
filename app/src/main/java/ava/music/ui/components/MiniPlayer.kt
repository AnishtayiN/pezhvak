package ava.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ava.music.data.Song
import ava.music.ui.ArtColors
import ava.music.ui.PlayerUi
import ava.music.ui.theme.LocalAvaExtras

/** Floating glass mini-player, tinted by the current artwork's colors. */
@Composable
fun MiniPlayer(
    song: Song?,
    ui: PlayerUi,
    artColors: ArtColors,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    coverRev: Int = 0,
) {
    val extras = LocalAvaExtras.current
    val interaction = remember { MutableInteractionSource() }
    val progress by animateFloatAsState(
        targetValue = if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(450), label = "miniProgress",
    )
    val tintBrush = Brush.linearGradient(listOf(artColors.primary, artColors.secondary))
    GlassCard(
        modifier.fillMaxWidth(),
        corner = 24.dp,
        strong = true,
        glowBorder = Brush.linearGradient(
            listOf(artColors.primary.copy(alpha = 0.55f), artColors.secondary.copy(alpha = 0.25f))
        ),
        background = if (extras.miniStyle == 1) Brush.linearGradient(
            listOf(artColors.primary.copy(alpha = 0.30f), artColors.secondary.copy(alpha = 0.18f))
        ) else null,
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(interaction, ripple()) { onOpen() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SongArtwork(song, Modifier.size(46.dp), corner = 13.dp, maxPx = 128, coverRev = coverRev)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song?.title ?: ui.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song?.artist ?: ui.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.textDim,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape, ambientColor = artColors.primary, spotColor = artColors.primary)
                        .clip(CircleShape)
                        .background(tintBrush)
                        .clickable { onTogglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (ui.isPlaying) "توقف" else "پخش",
                        Modifier.size(25.dp),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.SkipNext, "بعدی", Modifier.size(24.dp).rtlMirror(), tint = extras.textDim)
                }
            }
            // Thin animated progress line tinted by the artwork
            Box(
                Modifier.fillMaxWidth().height(3.dp)
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(2.dp))
            ) {
                Box(Modifier.fillMaxSize().background(extras.border))
                Box(
                    Modifier.fillMaxWidth(progress).fillMaxHeight()
                        .background(tintBrush)
                )
            }
            Spacer(Modifier.height(7.dp))
        }
    }
}