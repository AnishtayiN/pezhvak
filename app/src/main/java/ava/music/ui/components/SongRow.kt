package ava.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ava.music.data.Song
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    glowColor: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    coverRev: Int = 0,
) {
    val extras = LocalAvaExtras.current
    val interaction = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(20.dp)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .then(
                if (isCurrent) Modifier.shadow(14.dp, cardShape, ambientColor = glowColor, spotColor = glowColor)
                else Modifier
            )
            .clickable(interaction, ripple()) { onClick() },
        corner = 20.dp,
        glowBorder = if (isCurrent) Brush.linearGradient(listOf(glowColor, glowColor.copy(alpha = 0.35f))) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SongArtwork(song, Modifier.size(56.dp), corner = 16.dp, maxPx = 128, coverRev = coverRev)
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCurrent) {
                        PlayingBars(isPlaying, glowColor, Modifier.size(width = 16.dp, height = 14.dp))
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isCurrent) glowColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    "${song.artist} • ${song.album}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                Format.duration(song.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = extras.textDim,
            )
            IconButton(onClick = onMore, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.MoreVert, "گزینه‌ها", Modifier.size(19.dp), tint = extras.textDim)
            }
        }
    }
}

/** Tiny animated equalizer bars shown next to the currently playing title. */
@Composable
private fun PlayingBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)), label = "eqPhase",
    )
    Canvas(modifier) {
        val barW = size.width / 5f
        for (i in 0 until 3) {
            val f = if (playing) 0.35f + 0.65f * abs(sin(phase + i * 1.1f)) else 0.3f
            val h = size.height * f
            drawRoundRect(
                color = color,
                topLeft = Offset(i * barW * 2f, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}