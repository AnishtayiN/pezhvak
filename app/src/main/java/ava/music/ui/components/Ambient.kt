package ava.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import ava.music.ui.theme.LocalAvaExtras
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Subtle ambient aurora that drifts slowly and breathes with playback.
 * All motion happens in the draw phase (no recomposition), so it stays cheap
 * even on mid-range devices.
 */
@Composable
fun AmbientGlow(
    playing: Boolean,
    modifier: Modifier = Modifier,
    palette: List<Color>? = null,
) {
    val extras = LocalAvaExtras.current
    val fallback = extras.gradientColors
    val target0 = palette?.getOrNull(0) ?: fallback[0]
    val target1 = palette?.getOrNull(1) ?: fallback[1]
    val target2 = palette?.getOrNull(2) ?: fallback[2]
    val c0 by animateColorAsState(target0, tween(900), label = "ambientColor0")
    val c1 by animateColorAsState(target1, tween(900), label = "ambientColor1")
    val c2 by animateColorAsState(target2, tween(900), label = "ambientColor2")
    val dark = extras.isDark

    val transition = rememberInfiniteTransition(label = "ambient")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(36000, easing = LinearEasing)), label = "phase",
    )
    val energy by animateFloatAsState(
        targetValue = if (playing) 1f else 0.55f,
        animationSpec = tween(1200), label = "energy",
    )

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val baseAlpha = (if (dark) 0.16f else 0.10f) * energy * (0.35f + extras.glow)
        val r = w * 0.95f

        fun blob(cx: Float, cy: Float, color: Color, alpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }

        val p = phase.toDouble()
        blob(
            cx = w * (0.85f + 0.18f * sin(p).toFloat()),
            cy = h * (0.06f + 0.05f * cos(p * 0.8).toFloat()),
            color = c0, alpha = baseAlpha,
        )
        blob(
            cx = w * (0.10f + 0.14f * cos(p * 0.6).toFloat()),
            cy = h * (0.38f + 0.10f * sin(p * 0.9).toFloat()),
            color = c1, alpha = baseAlpha * 0.8f,
        )
        blob(
            cx = w * (0.65f + 0.20f * sin(p * 0.4 + 1.5).toFloat()),
            cy = h * (0.92f + 0.06f * cos(p * 0.7).toFloat()),
            color = c2, alpha = baseAlpha * 0.7f,
        )
    }
}