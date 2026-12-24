package ava.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import ava.music.ui.theme.LocalAvaExtras

fun argbToCompose(argb: Long): Color = Color(argb.toInt())
fun composeToArgb(c: Color): Long =
    (0xFF000000L or (c.red * 255).toLong().shl(16) or (c.green * 255).toLong().shl(8) or (c.blue * 255).toLong())

/**
 * Color picker: saturation/value square + hue bar + hex input + quick palette
 * (e.g. colors extracted from the current cover). Persian labels.
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Long,
    palette: List<Long>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val extras = LocalAvaExtras.current
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toInt(), it) }
    }
    var hue by remember { mutableStateOf(hsv[0]) }
    var sat by remember { mutableStateOf(hsv[1]) }
    var value by remember { mutableStateOf(hsv[2]) }
    var hex by remember { mutableStateOf("%06X".format(initial and 0xFFFFFF)) }

    fun current(): Long = 0xFF000000L or android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)).toLong().and(0xFFFFFF)
    fun syncHex() { hex = "%06X".format(current() and 0xFFFFFF) }

    AvaDialog(
        onDismiss = onDismiss,
        title = title,
        confirmText = "انتخاب",
        onConfirm = { onPick(current()) },
        dismissText = "انصراف",
    ) {
        Column {
            val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
            // SV square
            Box(
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp))
                    .pointerInput(hue) {
                        detectTapGestures { o ->
                            sat = (o.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (o.y / size.height).coerceIn(0f, 1f)
                            syncHex()
                        }
                    }
                    .pointerInput(hue) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            sat = (change.position.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            syncHex()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(Color.White, radius = 9f, center = androidx.compose.ui.geometry.Offset(cx, cy),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
                }
            }
            Spacer(Modifier.height(12.dp))
            // Hue bar
            Canvas(
                Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(13.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { o -> hue = (o.x / size.width).coerceIn(0f, 1f) * 360f; syncHex() }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            hue = (change.position.x / size.width).coerceIn(0f, 1f) * 360f
                            syncHex()
                        }
                    }
            ) {
                val colors = (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }
                drawRect(Brush.horizontalGradient(colors))
                val cx = hue / 360f * size.width
                drawCircle(Color.White, radius = 10f, center = androidx.compose.ui.geometry.Offset(cx, size.height / 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(argbToCompose(current())).border(1.dp, extras.border, RoundedCornerShape(11.dp)))
                Spacer(Modifier.width(10.dp))
                OutlinedTextField(
                    value = hex,
                    onValueChange = { v ->
                        val clean = v.filter { it.isLetterOrDigit() }.take(6).uppercase()
                        hex = clean
                        if (clean.length == 6) {
                            runCatching {
                                val rgb = clean.toLong(16).toInt()
                                android.graphics.Color.colorToHSV(0xFF000000.toInt() or rgb, hsv)
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                            }
                        }
                    },
                    singleLine = true,
                    label = { Text("کد رنگ (Hex)") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                    modifier = Modifier.weight(1f),
                )
            }
            if (palette.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("از کاور آهنگ:", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                Spacer(Modifier.height(6.dp))
                Row {
                    palette.take(6).forEach { c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(argbToCompose(c))
                                .border(1.dp, extras.border, CircleShape)
                                .clickable {
                                    android.graphics.Color.colorToHSV(c.toInt(), hsv)
                                    hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                    syncHex()
                                }
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}
