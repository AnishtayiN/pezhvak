package ava.music.ui.screens

import android.content.Intent
import android.media.RingtoneManager
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import ava.music.util.RingtoneMaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Ringtone maker: pick a ≤60s segment, preview it, save & set as ringtone. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RingtoneScreen(vm: AppViewModel, song: Song, bottomPadding: Dp, onBack: () -> Unit) {
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    val maxMs = song.durationMs.coerceAtLeast(1000).toFloat()
    var range by remember { mutableStateOf(0f..minOf(30_000f, maxMs)) }
    var previewing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var needWriteSettings by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val supported = song.path.endsWith(".mp3", true) || song.path.endsWith(".m4a", true) ||
        song.path.endsWith(".aac", true) || song.path.endsWith(".mp4", true)

    // Stop preview at the segment end.
    LaunchedEffect(ui.positionMs, previewing) {
        if (previewing && ui.positionMs >= range.endInclusive.toLong()) {
            vm.togglePlayPause()
            previewing = false
        }
    }

    fun makeAndSet(type: Int) {
        busy = true
        scope.launch {
            val file: File? = withContext(Dispatchers.IO) {
                RingtoneMaker.trim(context, song, range.start.toLong(), range.endInclusive.toLong())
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
                Text("ساخت زنگ", style = MaterialTheme.typography.headlineSmall)
                Text(song.title, style = MaterialTheme.typography.bodySmall, color = extras.textDim, maxLines = 1)
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "بازه زنگ را انتخاب کنید (حداکثر ۶۰ ثانیه). فایل اصلی آهنگ دست‌نخورده می‌ماند.",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
                Spacer(Modifier.height(10.dp))
                RangeSlider(
                    value = range,
                    onValueChange = { newRange ->
                        val capped = if (newRange.endInclusive - newRange.start > 60_000f) {
                            newRange.start..(newRange.start + 60_000f)
                        } else newRange
                        range = capped
                    },
                    valueRange = 0f..maxMs,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(Format.duration(range.start.toLong()), style = MaterialTheme.typography.labelMedium, color = extras.textDim, modifier = Modifier.weight(1f))
                    Text(Format.duration(range.endInclusive.toLong()), style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                }
                Spacer(Modifier.height(10.dp))
                GradientButton(if (previewing) "توقف پیش‌نمایش" else "پیش‌نمایش بازه", onClick = {
                    if (previewing) {
                        vm.togglePlayPause()
                        previewing = false
                    } else {
                        vm.playSong(song)
                        vm.seekTo(range.start.toLong())
                        previewing = true
                    }
                }, icon = Icons.Rounded.PlayArrow)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (!supported) {
            GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
                Text(
                    "ساخت زنگ از این قالب پشتیبانی نمی‌شود؛ فقط MP3 و M4A.",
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
                    Row(Modifier.fillMaxWidth()) {
                        GradientButton("زنگ تماس", { makeAndSet(RingtoneManager.TYPE_RINGTONE) }, icon = Icons.Rounded.Phone, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        GradientButton("زنگ اعلان", { makeAndSet(RingtoneManager.TYPE_NOTIFICATION) }, icon = Icons.Rounded.Notifications, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        GradientButton("زنگ بیدارباش", { makeAndSet(RingtoneManager.TYPE_ALARM) }, icon = Icons.Rounded.Alarm, modifier = Modifier.weight(1f))
                    }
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