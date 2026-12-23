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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live glowing visualizer in three styles: 0 bars, 1 wave, 2 circle.
 * Pure Canvas — draw-phase only, negligible battery cost, animates only
 * while composed on screen.
 */
@Composable
fun GlowingWaveform(
    playing: Boolean,
    modifier: Modifier = Modifier,
    colorA: Color,
    colorB: Color,
    bars: Int = 40,
    style: Int = 0,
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
        when (style) {
            1 -> { // flowing wave
                val mid = h / 2f
                val path = Path()
                val glowPath = Path()
                val steps = 64
                for (i in 0..steps) {
                    val x = w * i / steps
                    val t = i.toFloat() / steps
                    val env = 0.3f + 0.7f * sin(t * PI).toFloat()
                    val y = mid + (h * 0.36f) * env * amplitude *
                        (sin(phase + t * 9f) * 0.6f + sin(phase2 + t * 5f) * 0.4f)
                    if (i == 0) { path.moveTo(x, y); glowPath.moveTo(x, y) }
                    else { path.lineTo(x, y); glowPath.lineTo(x, y) }
                }
                drawPath(glowPath, colorA.copy(alpha = 0.22f * amplitude), style = Stroke(width = 10f))
                drawPath(
                    path,
                    Brush.horizontalGradient(listOf(colorA, colorB)),
                    style = Stroke(width = 3.5f),
                )
            }
            2 -> { // circular equalizer
                val cx = w / 2f
                val cy = h / 2f
                val baseR = minOf(w, h) * 0.26f
                val count = 48
                for (i in 0 until count) {
                    val ang = (2 * PI * i / count) + phase * 0.15
                    val wave = abs(sin(phase + i * 0.5f)) * 0.6f + abs(sin(phase2 + i * 0.3f)) * 0.4f
                    val len = h * 0.06f + h * 0.20f * wave * amplitude
                    val x1 = cx + cos(ang).toFloat() * baseR
                    val y1 = cy + sin(ang).toFloat() * baseR
                    val x2 = cx + cos(ang).toFloat() * (baseR + len)
                    val y2 = cy + sin(ang).toFloat() * (baseR + len)
                    drawLine(
                        brush = Brush.linearGradient(listOf(colorA, colorB), Offset(x1, y1), Offset(x2, y2)),
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = 3.2f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
                drawCircle(colorA.copy(alpha = 0.14f * amplitude), baseR * 0.85f, Offset(cx, cy))
            }
            else -> { // classic bars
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
    }
}