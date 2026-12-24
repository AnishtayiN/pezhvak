package ava.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import kotlin.math.roundToInt

/**
 * SoundCloud-style waveform seek bar: real decoded peaks, played part in a
 * glowing gradient, tap/drag to seek with a time bubble. RTL: time flows
 * right → left, matching the rest of the Persian UI.
 */
@Composable
fun WaveformSeekBar(
    peaks: FloatArray,
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    glow: Color,
    glowB: Color,
    modifier: Modifier = Modifier,
    onSeek: (Long) -> Unit,
) {
    val extras = LocalAvaExtras.current
    val density = LocalDensity.current
    var dragFrac by remember { mutableStateOf<Float?>(null) }
    val max = durationMs.coerceAtLeast(1L)
    val progress = ((dragFrac?.times(max)) ?: positionMs.toFloat()).coerceIn(0f, max.toFloat()) / max
    var widthPx by remember { mutableStateOf(1f) }

    fun fracFromX(x: Float): Float = (1f - x / widthPx).coerceIn(0f, 1f) // RTL

    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(56.dp)) {
            Canvas(
                Modifier.fillMaxWidth().height(56.dp)
                    .pointerInput(enabled, peaks.size) {
                        widthPx = size.width.toFloat().coerceAtLeast(1f)
                        if (!enabled) return@pointerInput
                        detectTapGestures { offset -> onSeek((fracFromX(offset.x) * max).toLong()) }
                    }
                    .pointerInput(enabled, peaks.size) {
                        if (!enabled) return@pointerInput
                        detectDragGestures(
                            onDragStart = { offset -> widthPx = size.width.toFloat().coerceAtLeast(1f); dragFrac = fracFromX(offset.x) },
                            onDrag = { change, _ -> change.consume(); dragFrac = fracFromX(change.position.x) },
                            onDragEnd = { dragFrac?.let { onSeek((it * max).toLong()) }; dragFrac = null },
                            onDragCancel = { dragFrac = null },
                        )
                    }
            ) {
                widthPx = size.width
                val n = peaks.size
                val gap = size.width / n
                val barW = gap * 0.62f
                val mid = size.height / 2f
                val playedBrush = Brush.verticalGradient(listOf(glow, glowB))
                for (i in 0 until n) {
                    // RTL: bar 0 (start of song) on the right edge
                    val x = size.width - (i + 1) * gap + (gap - barW) / 2f
                    val t = i.toFloat() / n
                    val played = t <= progress
                    val h = (peaks[i] * size.height * 0.92f).coerceAtLeast(3f)
                    if (played) {
                        // soft glow behind played bars
                        drawRoundRect(
                            color = glow.copy(alpha = 0.22f * (0.4f + extras.glow)),
                            topLeft = Offset(x - barW * 0.35f, mid - h / 2 - 2f),
                            size = Size(barW * 1.7f, h + 4f),
                            cornerRadius = CornerRadius(barW),
                        )
                        drawRoundRect(
                            brush = playedBrush,
                            topLeft = Offset(x, mid - h / 2),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f),
                        )
                    } else {
                        drawRoundRect(
                            color = extras.textDim.copy(alpha = 0.38f),
                            topLeft = Offset(x, mid - h / 2),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f),
                        )
                    }
                }
                // playhead line (RTL position)
                val px = size.width * (1f - progress)
                drawLine(
                    color = Color.White.copy(alpha = 0.85f),
                    start = Offset(px, 2f), end = Offset(px, size.height - 2f),
                    strokeWidth = 2f,
                )
            }
            // Time bubble while dragging
            dragFrac?.let { f ->
                val bubbleX = with(density) {
                    (widthPx * (1f - f)).toInt() - 28.dp.roundToPx()
                }
                Box(
                    Modifier
                        .offset { IntOffset(bubbleX.coerceAtLeast(0), 0) }
                        .clip(RoundedCornerShape(10.dp))
                        .background(extras.bg2)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        Format.duration((f * max).toLong()),
                        style = MaterialTheme.typography.labelSmall,
                        color = glow,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
            // RTL row: first child on the right = elapsed
            Text(Format.duration((progress * max).toLong()), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
            Text(Format.duration(durationMs), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
        }
    }
}
