package ava.music.ui.screens

import android.content.Intent
import android.media.RingtoneManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.AudioProcessing
import ava.music.util.Format
import ava.music.util.RingtoneMaker
import ava.music.util.WaveformCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ringtone trimmer: zoomable real waveform, ms-precise handles, loop preview, fade/normalize. */
@Composable
fun RingtoneScreen(vm: AppViewModel, song: Song, bottomPadding: Dp, onBack: () -> Unit) {
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    val maxMs = song.durationMs.coerceAtLeast(1000)
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(minOf(30_000L, maxMs)) }
    var zoom by remember { mutableStateOf(1f) }
    var viewStart by remember { mutableLongStateOf(0L) }
    var previewing by remember { mutableStateOf(false) }
    var loop by remember { mutableStateOf(true) }
    var fade by remember { mutableStateOf(false) }
    var normalize by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var needWriteSettings by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val supported = song.path.endsWith(".mp3", true) || song.path.endsWith(".m4a", true) ||
        song.path.endsWith(".aac", true) || song.path.endsWith(".mp4", true)

    val peaks by produceState<FloatArray?>(null, song.id) {
        value = WaveformCache.compute(context, song, WaveformCache.TRIM_BARS)
            ?: WaveformCache.fallback(song.id, WaveformCache.TRIM_BARS)
    }

    val viewSpan = (maxMs / zoom).toLong().coerceAtLeast(2000)
    viewStart = viewStart.coerceIn(0, (maxMs - viewSpan).coerceAtLeast(0))

    fun setRange(s: Long, e: Long) {
        startMs = s.coerceIn(0, maxMs - 500)
        endMs = e.coerceIn(startMs + 500, minOf(startMs + 60_000, maxMs))
    }

    // Preview: stop or loop at the segment end.
    LaunchedEffect(ui.positionMs, previewing, loop, endMs, startMs) {
        if (previewing && ui.positionMs >= endMs) {
            if (loop) vm.seekTo(startMs)
            else { vm.togglePlayPause(); previewing = false }
        }
    }

    fun makeAndSet(type: Int) {
        busy = true
        scope.launch {
            val file: File? = withContext(Dispatchers.IO) {
                if (fade || normalize) {
                    val gain = if (normalize) {
                        val peak = AudioProcessing.peakOf(context, song.contentUri, startMs, endMs)
                        if (peak > 0.01f) (0.95f / peak).coerceIn(0.5f, 8f) else 1f
                    } else 1f
                    val dir = File(context.cacheDir, "ringtone").apply { mkdirs() }
                    val out = File(dir, "pezhvak_ring_${song.id}.m4a")
                    val ok = AudioProcessing.transcode(
                        context, song.contentUri, startMs, endMs, null,
                        if (fade) 600 else 0, if (fade) 900 else 0, gain, out,
                    )
                    if (ok) out else null
                } else {
                    RingtoneMaker.trim(context, song, startMs, endMs)
                }
            }
            if (file == null) {
                busy = false
                errorMsg = "بریدن این فایل ممکن نشد. فقط MP3 و M4A پشتیبانی می‌شوند."
                return@launch
            }
            val result = withContext(Dispatchers.IO) { RingtoneMaker.setAs(context, file, type) }
            busy = false
            when (result) {
                is RingtoneMaker.Result.Ok -> vm.notify("زنگ تنظیم شد")
                is RingtoneMaker.Result.NeedWriteSettings -> needWriteSettings = true
                is RingtoneMaker.Result.Error -> errorMsg = result.messageFa
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.MusicNote, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("زنگ‌ساز", style = MaterialTheme.typography.headlineSmall)
                Text(song.title, style = MaterialTheme.typography.bodySmall, color = extras.textDim, maxLines = 1)
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "بازه را روی موج صدا انتخاب کنید (حداکثر ۶۰ ثانیه). با دو انگشت بزرگ‌نمایی کنید؛ دستگیره‌ها را بکشید. فایل اصلی دست‌نخورده می‌ماند.",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
                Spacer(Modifier.height(10.dp))
                TrimWaveform(
                    peaks = peaks,
                    maxMs = maxMs,
                    viewStart = viewStart,
                    viewSpan = viewSpan,
                    startMs = startMs,
                    endMs = endMs,
                    playheadMs = if (previewing) ui.positionMs else null,
                    onZoomPan = { zoomFactor, panMs ->
                        zoom = (zoom * zoomFactor).coerceIn(1f, 24f)
                        val newSpan = (maxMs / zoom).toLong().coerceAtLeast(2000)
                        viewStart = (viewStart + panMs).coerceIn(0, (maxMs - newSpan).coerceAtLeast(0))
                    },
                    onHandle = { isStart, deltaMs ->
                        if (isStart) setRange(startMs + deltaMs, endMs)
                        else setRange(startMs, endMs + deltaMs)
                    },
                )
                Spacer(Modifier.height(8.dp))
                TimeControls(
                    startMs = startMs, endMs = endMs, maxMs = maxMs,
                    onSet = { s, e -> setRange(s, e) },
                    onSnap = {
                        val p = peaks ?: return@TimeControls
                        val centerIdx = (startMs.toFloat() / maxMs * p.size).toInt()
                        val window = (2000f / maxMs * p.size).toInt().coerceAtLeast(1)
                        var best = centerIdx
                        for (i in (centerIdx - window).coerceAtLeast(0)..(centerIdx + window).coerceAtMost(p.lastIndex)) {
                            if (p[i] > p[best]) best = i
                        }
                        val snapped = (best.toFloat() / p.size * maxMs).toLong()
                        setRange(snapped, snapped + (endMs - startMs))
                        vm.notify("به نزدیک‌ترین اوج صدا چسبید")
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("پیش‌تنظیم:", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                    listOf(15, 30, 45, 60).forEach { sec ->
                        TextButton(onClick = { setRange(startMs, startMs + sec * 1000L) }) {
                            Text("${Format.count(sec)} ث", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("پیش‌نمایش حلقه‌ای", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = loop, onCheckedChange = { loop = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("محو شدن ابتدا/انتها + یکنواختی صدا", style = MaterialTheme.typography.bodyMedium)
                        Text("فید و نرمال‌سازی (خروجی M4A)", style = MaterialTheme.typography.labelSmall, color = extras.textDim)
                    }
                    Switch(checked = fade, onCheckedChange = { fade = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = normalize, onCheckedChange = { normalize = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
                }
                Spacer(Modifier.height(8.dp))
                GradientButton(if (previewing) "توقف پیش‌نمایش" else "پیش‌نمایش بازه", onClick = {
                    if (previewing) {
                        vm.togglePlayPause()
                        previewing = false
                    } else {
                        vm.playSong(song)
                        vm.seekTo(startMs)
                        previewing = true
                    }
                }, icon = Icons.Rounded.PlayArrow)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (!supported && !fade && !normalize) {
            GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
                Text(
                    "برش سریع فقط MP3 و M4A؛ برای این قالب، فید/یکنواختی را روشن کنید تا خروجی M4A ساخته شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                Column(Modifier.padding(16.dp)) {
                    Text("ذخیره و تنظیم به‌عنوان…", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    GradientButton("زنگ تماس", { makeAndSet(RingtoneManager.TYPE_RINGTONE) }, icon = Icons.Rounded.Phone, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    GradientButton("زنگ اعلان", { makeAndSet(RingtoneManager.TYPE_NOTIFICATION) }, icon = Icons.Rounded.Notifications, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    GradientButton("زنگ بیدارباش", { makeAndSet(RingtoneManager.TYPE_ALARM) }, icon = Icons.Rounded.Alarm, modifier = Modifier.fillMaxWidth())
                    if (busy) {
                        Spacer(Modifier.height(10.dp))
                        Text("در حال ساخت…", style = MaterialTheme.typography.bodySmall, color = extras.textDim)
                    }
                }
            }
        }
        Spacer(Modifier.height(bottomPadding + 16.dp))
    }

    if (needWriteSettings) {
        AvaDialog(
            onDismiss = { needWriteSettings = false },
            title = "اجازه تغییر تنظیمات",
            confirmText = "باز کردن تنظیمات",
            onConfirm = {
                needWriteSettings = false
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                    )
                }
            },
            dismissText = "بعداً",
        ) {
            Text("برای تنظیم زنگ پیش‌فرض، اجازه «تغییر تنظیمات سیستم» را به پژواک بدهید و دوباره تلاش کنید.")
        }
    }
    errorMsg?.let { msg ->
        AvaDialog(onDismiss = { errorMsg = null }, title = "مشکلی پیش آمد", dismissText = "بستن") {
            Text(msg)
        }
    }
}

/** Zoomable waveform with a highlighted selection and two draggable handles (LTR time axis). */
@Composable
private fun TrimWaveform(
    peaks: FloatArray?,
    maxMs: Long,
    viewStart: Long,
    viewSpan: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long?,
    onZoomPan: (Float, Long) -> Unit,
    onHandle: (Boolean, Long) -> Unit,
) {
    val extras = LocalAvaExtras.current
    val density = LocalDensity.current
    var widthPx by remember { mutableStateOf(1f) }
    val glow = MaterialTheme.colorScheme.primary
    val glowB = MaterialTheme.colorScheme.secondary
    val heightDp = 110.dp

    fun xOf(ms: Long): Float = ((ms - viewStart).toFloat() / viewSpan * widthPx)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().height(heightDp).clip(RoundedCornerShape(14.dp)).background(extras.bg2)) {
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(maxMs) {
                        detectTransformGestures { _, pan, zoomChange, _ ->
                            widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val panMs = (-pan.x / widthPx * viewSpan).toLong()
                            onZoomPan(zoomChange, panMs)
                        }
                    }
            ) {
                widthPx = size.width
                val p = peaks
                val mid = size.height / 2f
                if (p != null) {
                    val n = p.size
                    for (x in 0 until size.width.toInt() step 3) {
                        val ms = viewStart + (x / size.width * viewSpan).toLong()
                        val idx = (ms.toFloat() / maxMs * n).toInt().coerceIn(0, n - 1)
                        val h = (p[idx] * size.height * 0.9f).coerceAtLeast(2f)
                        val inSel = ms in startMs..endMs
                        drawRoundRect(
                            color = if (inSel) glow else extras.textDim.copy(alpha = 0.35f),
                            topLeft = Offset(x.toFloat(), mid - h / 2),
                            size = Size(2f, h),
                            cornerRadius = CornerRadius(1f),
                        )
                    }
                } else {
                    drawRect(extras.border.copy(alpha = 0.3f))
                }
                // selection edges
                val sx = xOf(startMs).coerceIn(0f, size.width)
                val ex = xOf(endMs).coerceIn(0f, size.width)
                drawRect(glow.copy(alpha = 0.10f), topLeft = Offset(sx, 0f), size = Size((ex - sx).coerceAtLeast(0f), size.height))
                drawLine(glow, Offset(sx, 0f), Offset(sx, size.height), 3f)
                drawLine(glowB, Offset(ex, 0f), Offset(ex, size.height), 3f)
                playheadMs?.let {
                    val px = xOf(it)
                    if (px in 0f..size.width) drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2f)
                }
            }
            // draggable handle grips
            listOf(true, false).forEach { isStart ->
                val ms = if (isStart) startMs else endMs
                val x = xOf(ms)
                if (x in -30f..widthPx + 30f) {
                    Box(
                        Modifier
                            .offset { IntOffset((x - 14.dp.toPx()).toInt(), 0) }
                            .width(28.dp).height(heightDp)
                            .pointerInput(isStart, viewSpan, widthPx) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    val deltaMs = (drag.x / widthPx.coerceAtLeast(1f) * viewSpan).toLong()
                                    onHandle(isStart, deltaMs)
                                }
                            },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            Modifier.padding(top = 2.dp).size(18.dp).clip(CircleShape)
                                .background(if (isStart) glow else glowB)
                        )
                    }
                }
            }
        }
    }
}

/** Exact times (m:ss.mmm), ±0.1s / ±1s nudges and snap-to-peak. */
@Composable
private fun TimeControls(
    startMs: Long,
    endMs: Long,
    maxMs: Long,
    onSet: (Long, Long) -> Unit,
    onSnap: () -> Unit,
) {
    val extras = LocalAvaExtras.current
    fun fmt(ms: Long): String =
        String.format(java.util.Locale.US, "%d:%02d.%03d", ms / 60000, (ms % 60000) / 1000, ms % 1000)
    fun parse(s: String): Long? {
        val m = Regex("(\\d+):(\\d{1,2})(?:\\.(\\d{1,3}))?").find(s.trim()) ?: return null
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val frac = m.groupValues[3].padEnd(3, '0').ifEmpty { "000" }.toLongOrNull() ?: 0
        return min * 60000 + sec * 1000 + frac
    }
    var startText by remember(startMs) { mutableStateOf(fmt(startMs)) }
    var endText by remember(endMs) { mutableStateOf(fmt(endMs)) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = startText,
                onValueChange = { startText = it; parse(it)?.let { p -> onSet(p, endMs) } },
                singleLine = true,
                label = { Text("شروع") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = endText,
                onValueChange = { endText = it; parse(it)?.let { p -> onSet(startMs, p) } },
                singleLine = true,
                label = { Text("پایان") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("شروع:", style = MaterialTheme.typography.labelSmall, color = extras.textDim)
            NudgeBtn("−۱ث") { onSet(startMs - 1000, endMs) }
            NudgeBtn("−۰٫۱") { onSet(startMs - 100, endMs) }
            NudgeBtn("+۰٫۱") { onSet(startMs + 100, endMs) }
            NudgeBtn("+۱ث") { onSet(startMs + 1000, endMs) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("پایان:", style = MaterialTheme.typography.labelSmall, color = extras.textDim)
            NudgeBtn("−۱ث") { onSet(startMs, endMs - 1000) }
            NudgeBtn("−۰٫۱") { onSet(startMs, endMs - 100) }
            NudgeBtn("+۰٫۱") { onSet(startMs, endMs + 100) }
            NudgeBtn("+۱ث") { onSet(startMs, endMs + 1000) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "طول: ${Format.persianDigits(String.format(java.util.Locale.US, "%.1f", (endMs - startMs) / 1000f))} ثانیه",
                style = MaterialTheme.typography.labelMedium, color = extras.textDim, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSnap) {
                Text("چسبیدن به اوج صدا", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun NudgeBtn(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}
