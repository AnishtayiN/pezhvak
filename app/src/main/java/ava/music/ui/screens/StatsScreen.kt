package ava.music.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.ui.AppViewModel
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import ava.music.util.ShareCards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Listening statistics: totals, tops, plays-per-day chart, shareable card. */
@Composable
fun StatsScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit, onOpenDuplicates: () -> Unit) {
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val plays by vm.stats.plays.collectAsStateWithLifecycle()
    val totalSec by vm.stats.totalSec.collectAsStateWithLifecycle()
    val daily by vm.stats.daily.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()

    val topSongs = vm.stats.topSongs(5).mapNotNull { (id, count) ->
        songs.find { it.id == id }?.let { it to count }
    }
    val topArtists = songs.groupBy { it.artist }
        .map { (artist, list) -> artist to list.sumOf { plays[it.id] ?: 0 } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(3)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.BarChart, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Text("آمار شنیدن", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
            Column(Modifier.padding(18.dp)) {
                val h = totalSec / 3600; val m = (totalSec % 3600) / 60
                Text("زمان گوش دادن", style = MaterialTheme.typography.bodySmall, color = extras.textDim)
                Text(
                    "${Format.count(h.toInt())} ساعت و ${Format.count(m.toInt())} دقیقه",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${Format.count(songs.size)} آهنگ در کتابخانه • ${Format.count(plays.values.sum())} پخش ثبت‌شده",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
            Column(Modifier.padding(16.dp)) {
                Text("۱۴ روز اخیر", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                val today = System.currentTimeMillis() / 86_400_000L
                val days = (13 downTo 0).map { today - it }
                val values = days.map { daily[it] ?: 0L }
                val maxV = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
                val barBrush = Brush.verticalGradient(listOf(extras.gradientColors[0], extras.gradientColors[1]))
                val dimColor = extras.border
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val gap = size.width / (days.size * 2f)
                    days.forEachIndexed { i, _ ->
                        val v = values[i]
                        val barH = (size.height * (v.toFloat() / maxV)).coerceAtLeast(4f)
                        val x = i * gap * 2 + gap / 2
                        drawRoundRect(
                            brush = if (v > 0) barBrush else androidx.compose.ui.graphics.SolidColor(dimColor),
                            topLeft = Offset(x, size.height - barH),
                            size = Size(gap, barH),
                            cornerRadius = CornerRadius(gap / 2),
                        )
                    }
                }
                if (values.all { it == 0L }) {
                    Text(
                        "هنوز چیزی ثبت نشده؛ چند آهنگ پخش کنید تا نمودار جان بگیرد.",
                        style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        if (topSongs.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                Column(Modifier.padding(16.dp)) {
                    Text("آهنگ‌های برتر", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    topSongs.forEachIndexed { i, (song, count) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Format.count(i + 1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, style = MaterialTheme.typography.bodySmall, color = extras.textDim, maxLines = 1)
                            }
                            Text("${Format.count(count)} پخش", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (topArtists.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                Column(Modifier.padding(16.dp)) {
                    Text("خواننده‌های برتر", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    topArtists.forEach { (artist, count) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(artist, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Format.count(count)} پخش", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton("کارت «پژواکِ من»", onClick = {
                scope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        ShareCards.statsCard(
                            context, totalSec, songs.size,
                            topSongs.firstOrNull()?.first?.title ?: "—",
                            topArtists.firstOrNull()?.first ?: "—",
                            android.graphics.Color.parseColor("#A78BFA"),
                        )
                    }
                    val uri = ShareCards.shareUri(context, bmp, "pezhvak_man")
                    bmp.recycle()
                    if (uri != null) {
                        runCatching {
                            context.startActivity(Intent.createChooser(ShareCards.shareIntent(uri), "اشتراک‌گذاری پژواکِ من"))
                        }
                    } else vm.notify("ساخت کارت ممکن نشد")
                }
            }, icon = Icons.Rounded.Share, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        GlassCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).padding(0.dp), corner = 20.dp) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("پیدا کردن آهنگ‌های تکراری", style = MaterialTheme.typography.titleSmall)
                    Text("بررسی امن — هیچ چیزی خودکار حذف نمی‌شود", style = MaterialTheme.typography.bodySmall, color = extras.textDim)
                }
                GradientButton("بررسی", onOpenDuplicates)
            }
        }
        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}