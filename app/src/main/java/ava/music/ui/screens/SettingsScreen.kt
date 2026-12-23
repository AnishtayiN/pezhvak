package ava.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.SortOrder
import ava.music.data.ThemeMode
import ava.music.ui.AppViewModel
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.DefaultPlayerStepsDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.components.PezhvakLogo
import ava.music.ui.components.openDefaultPlayerSettings
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.CrashReporter

@Composable
fun SettingsScreen(vm: AppViewModel, bottomPadding: Dp) {
    val theme by vm.settings.theme.collectAsStateWithLifecycle()
    val sort by vm.settings.sort.collectAsStateWithLifecycle()
    val rotateCover by vm.settings.rotateCover.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    var showReport by remember { mutableStateOf(false) }
    var showDefaultSteps by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Text(
            "تنظیمات",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 12.dp),
        )

        SettingsCard(Icons.Rounded.DarkMode, "پوسته") {
            ThemeMode.entries.forEach { mode ->
                RadioRow(mode.labelFa, theme == mode) { vm.settings.setTheme(mode) }
            }
        }
        Spacer(Modifier.height(12.dp))
        SettingsCard(Icons.AutoMirrored.Rounded.Sort, "مرتب‌سازی کتابخانه") {
            SortOrder.entries.forEach { order ->
                RadioRow(order.labelFa, sort == order) { vm.settings.setSort(order) }
            }
        }
        Spacer(Modifier.height(12.dp))
        SettingsCard(Icons.Rounded.Album, "پخش‌کننده") {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable { vm.settings.setRotateCover(!rotateCover) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("چرخش کاور هنگام پخش", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "کاور آهنگ مثل صفحه گرامافون می‌چرخد",
                        style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                    )
                }
                Switch(
                    checked = rotateCover,
                    onCheckedChange = { vm.settings.setRotateCover(it) },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SettingsCard(Icons.Rounded.PlayCircle, "پخش‌کننده پیش‌فرض موسیقی") {
            Text(
                "اگر پژواک پخش‌کننده پیش‌فرض گوشی باشد، آهنگ‌هایی که از مدیریت فایل یا برنامه‌های دیگر باز می‌کنید، مستقیم در پژواک پخش می‌شوند.",
                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable { showDefaultSteps = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayCircle, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("تنظیم پژواک به‌عنوان پیش‌فرض", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.height(12.dp))
        SettingsCard(Icons.Rounded.BugReport, "گزارش خطا") {
            Text(
                "اگر مشکلی پیش بیاید، گزارش آن اینجا نگه داشته می‌شود تا بتوانید کپی و ارسال کنید.",
                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable {
                        report = CrashReporter.read(context)
                        showReport = true
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.BugReport, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("مشاهده آخرین گزارش", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.height(12.dp))
        SettingsCard(Icons.Rounded.Info, "درباره پژواک") {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PezhvakLogo(size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("پژواک — نسخه ۴٫۰٫۰", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "پخش‌کننده موسیقی محلی با پشتیبانی از MP3، FLAC، WAV، OGG و M4A. پخش در پس‌زمینه، کنترل از صفحه قفل و اعلان، و پخش فایل‌ها از برنامه‌های دیگر.",
                        style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                    )
                }
            }
        }
        Spacer(Modifier.height(bottomPadding + 16.dp))
    }

    if (showReport) {
        AvaDialog(
            onDismiss = {
                if (report != null) CrashReporter.clear(context)
                showReport = false
            },
            title = "گزارش خطا",
            confirmText = if (report != null) "کپی گزارش" else null,
            onConfirm = if (report != null) {
                {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pezhvak error report", report))
                    vm.notify("گزارش کپی شد")
                }
            } else null,
            dismissText = if (report != null) "پاک کردن و بستن" else "بستن",
        ) {
            if (report == null) {
                Text("هیچ خطایی ثبت نشده است. همه‌چیز خوب پیش می‌رود!")
            } else {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        report!!,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                    )
                }
            }
        }
    }

    if (showDefaultSteps) {
        DefaultPlayerStepsDialog(
            onOpenSettings = { showDefaultSteps = false; openDefaultPlayerSettings(context) },
            onDismiss = { showDefaultSteps = false },
        )
    }
}

@Composable
private fun SettingsCard(icon: ImageVector, title: String, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
        Column(Modifier.padding(vertical = 14.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                GradientIconBadge(icon, size = 36.dp, corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
            null, Modifier.size(20.dp),
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}