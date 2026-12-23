package ava.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Glowing waveform that breathes while music plays and settles to a calm
 * low idle when paused. Pure Canvas — draw-phase only, negligible battery
 * cost, and it only animates while composed on screen.
 */
@Composable
fun GlowingWaveform(
    playing: Boolean,
    modifier: Modifier = Modifier,
    colorA: Color,
    colorB: Color,
    bars: Int = 40,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "phase",
    )
    val phase2 by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing)), label = "phase2",
    )
    val amplitude by animateFloatAsState(
        targetValue = if (playing) 1f else 0.14f,
        animationSpec = tween(650), label = "amp",
    )

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val gap = w / (bars * 2f - 1f)
        val barW = gap
        val mid = h / 2f
        for (i in 0 until bars) {
            val t = i / (bars - 1f)
            val envelope = 0.35f + 0.65f * sin(t * PI).toFloat()
            val wave = abs(sin(phase + i * 0.55f)) * 0.6f + abs(sin(phase2 + i * 0.23f)) * 0.4f
            val barH = (h * 0.12f + h * 0.82f * wave * envelope * amplitude).coerceAtLeast(3f)
            val x = i * gap * 2f
            val brush = Brush.verticalGradient(
                listOf(colorA.copy(alpha = 0.95f), colorB.copy(alpha = 0.85f)),
                startY = mid - barH / 2, endY = mid + barH / 2,
            )
            drawRoundRect(
                color = colorA.copy(alpha = 0.16f * amplitude),
                topLeft = Offset(x - barW * 0.45f, mid - barH / 2 - 3f),
                size = Size(barW * 1.9f, barH + 6f),
                cornerRadius = CornerRadius(barW),
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, mid - barH / 2),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}