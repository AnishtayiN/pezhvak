package ava.music.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import ava.music.data.CoverStore
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GradientButton
import ava.music.ui.components.LoadingState
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.CropMath
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Square cover cropper with pinch-zoom and drag. The result is a square
 * bitmap downscaled/compressed by CoverStore; the source photo is untouched.
 */
@Composable
fun CropScreen(uri: Uri, onDone: (Bitmap?) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val extras = LocalAvaExtras.current
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(uri) {
        bmp = withContext(Dispatchers.IO) { CoverStore.decodeSafe(context, uri, 1024) }
        failed = bmp == null
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding()
    ) {
        val viewDp = minOf(maxWidth, maxHeight) - 56.dp
        val viewPx = with(LocalDensity.current) { viewDp.roundToPx() }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Text("برش عکس کاور", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "عکس را جابه‌جا کنید و بزرگ‌نمایی را تنظیم کنید؛ مربع ذخیره می‌شود.",
                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
            )
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.size(viewDp).clip(RoundedCornerShape(26.dp))
                    .background(extras.glassStrong)
                    .pointerInput(bmp) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val b = bmp ?: return@detectTransformGestures
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            val (cx, cy) = CropMath.clampOffset(
                                b.width, b.height, viewPx, scale,
                                offset.x + pan.x, offset.y + pan.y,
                            )
                            offset = Offset(cx, cy)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val b = bmp
                when {
                    failed -> EmptyState(Icons.Rounded.BrokenImage, "عکس باز نشد", "این فایل تصویری قابل خواندن نیست.")
                    b == null -> LoadingState("در حال آماده‌سازی عکس…")
                    else -> Image(
                        bitmap = b.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("بزرگ‌نمایی", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                Slider(
                    value = scale,
                    onValueChange = { newScale ->
                        val b = bmp
                        scale = newScale.coerceIn(1f, 5f)
                        if (b != null) {
                            val (cx, cy) = CropMath.clampOffset(b.width, b.height, viewPx, scale, offset.x, offset.y)
                            offset = Offset(cx, cy)
                        }
                    },
                    valueRange = 1f..5f,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                TextButton(onClick = onCancel) { Text("انصراف", color = extras.textDim) }
                GradientButton("ذخیره کاور", onClick = {
                    val b = bmp
                    if (b == null) { onDone(null); return@GradientButton }
                    val cropped = runCatching {
                        val (x, y, size) = CropMath.sourceRect(b.width, b.height, viewPx, scale, offset.x, offset.y)
                        Bitmap.createBitmap(b, x, y, size.coerceAtLeast(1), size.coerceAtLeast(1))
                    }.getOrNull()
                    onDone(cropped)
                })
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}