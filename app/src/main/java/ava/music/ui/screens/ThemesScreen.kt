package ava.music.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.ThemeSpec
import ava.music.ui.AppViewModel
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.components.argbToCompose
import ava.music.ui.theme.LocalAvaExtras
import ava.music.data.ThemeCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «تم برنامه»: gorgeous ready presets + saved custom themes, one-tap apply. */
@Composable
fun ThemesScreen(
    vm: AppViewModel,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onEditTheme: (String) -> Unit, // "new" or custom id
) {
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spec by vm.themeSpec.collectAsStateWithLifecycle()
    val custom by vm.themes.custom.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<ThemeSpec?>(null) }

    // Export: all custom themes + photos in one file
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = buildString {
                        appendLine(ThemeCodec.EXPORT_MAGIC)
                        custom.forEach { t ->
                            appendLine("THEME\t${ThemeCodec.encode(t)}")
                            if (t.photo.isNotEmpty()) {
                                vm.themes.photoFile(t.photo)?.let { f ->
                                    appendLine("PHOTO\t${t.photo}\t${android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)}")
                                }
                            }
                        }
                    }
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
                }.getOrDefault(false)
            }
            vm.notify(if (ok) "تم‌ها ذخیره شدند" else "ذخیره فایل تم ممکن نشد")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: return@runCatching false
                    val lines = raw.lineSequence().toList()
                    if (lines.firstOrNull()?.trim() != ThemeCodec.EXPORT_MAGIC) return@runCatching false
                    val themes = StringBuilder()
                    lines.drop(1).forEach { line ->
                        when {
                            line.startsWith("THEME\t") -> themes.appendLine(line.removePrefix("THEME\t"))
                            line.startsWith("PHOTO\t") -> {
                                val parts = line.removePrefix("PHOTO\t").split('\t')
                                if (parts.size == 2) {
                                    runCatching {
                                        vm.themes.restorePhoto(parts[0], android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP))
                                    }
                                }
                            }
                        }
                    }
                    val before = vm.themes.custom.value.size
                    vm.themes.importText(themes.toString())
                    vm.themes.custom.value.size >= before && themes.isNotEmpty()
                }.getOrDefault(false)
            }
            vm.notify(if (ok) "تم‌ها وارد شدند" else "فایل تم معتبر نیست")
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.Palette, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Text("تم برنامه", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "presetsLabel") {
                Text("پیش‌تنظیم‌های آماده", style = MaterialTheme.typography.titleMedium)
            }
            // preset cards in rows of two
            val rows = ThemeSpec.PRESETS.chunked(2)
            items(rows, key = { it.first().id }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { preset ->
                        ThemePresetCard(
                            preset = preset,
                            selected = spec.id == preset.id,
                            modifier = Modifier.weight(1f),
                        ) { vm.applyTheme(preset.id) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item(key = "customLabel") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تم‌های دلخواه من", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onEditTheme("new") }) {
                        Icon(Icons.Rounded.Add, "تم جدید", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            items(custom, key = { it.id }) { theme ->
                var menu by remember { mutableStateOf(false) }
                GlassCard(
                    Modifier.fillMaxWidth().clickable { vm.applyTheme(theme.id) },
                    corner = 20.dp,
                    glowBorder = if (spec.id == theme.id) Brush.linearGradient(
                        listOf(argbToCompose(theme.primary), argbToCompose(theme.accent))
                    ) else null,
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ThemeSwatch(theme, Modifier.size(46.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(theme.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (spec.id == theme.id) "فعال" else "برای اعمال بزنید",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (spec.id == theme.id) MaterialTheme.colorScheme.primary else extras.textDim,
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌ها", Modifier.size(19.dp), tint = extras.textDim) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = extras.bg2) {
                                DropdownMenuItem(
                                    text = { Text("ویرایش", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = MaterialTheme.colorScheme.onSurface) },
                                    onClick = { menu = false; onEditTheme(theme.id) },
                                )
                                DropdownMenuItem(
                                    text = { Text("کپی کردن", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurface) },
                                    onClick = { menu = false; vm.themes.duplicate(theme.id)?.let { onEditTheme(it.id) } },
                                )
                                DropdownMenuItem(
                                    text = { Text("حذف", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; deleteTarget = theme },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "builder") {
                GradientButton("ساخت تم دلخواه من", { onEditTheme("new") }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
            }
            item(key = "exportImport") {
                GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
                    Column(Modifier.padding(14.dp)) {
                        Text("جابجایی تم‌ها", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "تم‌های دلخواه (با عکس پس‌زمینه) در یک فایل ذخیره می‌شوند و روی گوشی دیگر وارد می‌شوند.",
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GradientButton("خروجی گرفتن", {
                                runCatching { exportLauncher.launch("pezhvak-themes.pezhvaktheme") }
                            }, icon = Icons.Rounded.Upload, modifier = Modifier.weight(1f))
                            GradientButton("وارد کردن", {
                                runCatching { importLauncher.launch(arrayOf("*/*")) }
                            }, icon = Icons.Rounded.Download, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            item(key = "pad") { Spacer(Modifier.height(bottomPadding)) }
        }
    }

    deleteTarget?.let { theme ->
        AvaDialog(
            onDismiss = { deleteTarget = null },
            title = "حذف تم",
            confirmText = "حذف",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                if (vm.themeSpec.value.id == theme.id) vm.applyTheme("pezhvak")
                vm.themes.delete(theme.id)
                deleteTarget = null
                vm.notify("تم حذف شد")
            },
            dismissText = "انصراف",
        ) { Text("«${theme.name}» حذف شود؟") }
    }
}

/** Live preview card for a preset: background, gradient bar, glass chip, name. */
@Composable
private fun ThemePresetCard(preset: ThemeSpec, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val extras = LocalAvaExtras.current
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp * extras.cornerScale))
            .background(argbToCompose(preset.bg))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) Brush.linearGradient(listOf(argbToCompose(preset.primary), argbToCompose(preset.accent)))
                else Brush.linearGradient(listOf(extras.border, extras.border)),
                RoundedCornerShape(20.dp * extras.cornerScale),
            )
            .clickable { onClick() }
    ) {
        Column(Modifier.padding(12.dp)) {
            // mini aurora preview
            Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(argbToCompose(preset.bg2))) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            listOf(argbToCompose(preset.primary).copy(alpha = 0.5f), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(160f, 20f), radius = 220f,
                        )
                    )
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            listOf(argbToCompose(preset.accent).copy(alpha = 0.4f), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(40f, 90f), radius = 200f,
                        )
                    )
                )
                // fake mini player bar
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(6.dp).height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(argbToCompose(preset.text).copy(alpha = 0.12f))
                ) {
                    Box(
                        Modifier.fillMaxWidth(0.45f).height(14.dp).clip(RoundedCornerShape(7.dp))
                            .background(Brush.horizontalGradient(listOf(argbToCompose(preset.primary), argbToCompose(preset.accent))))
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    preset.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = argbToCompose(preset.text),
                    modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (selected) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(Brush.linearGradient(listOf(argbToCompose(preset.primary), argbToCompose(preset.accent)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(13.dp), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatch(theme: ThemeSpec, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(argbToCompose(theme.bg)), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(26.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(argbToCompose(theme.primary), argbToCompose(theme.accent), argbToCompose(theme.accent2))))
        )
    }
}
