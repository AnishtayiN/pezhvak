package ava.music.ui.components

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ava.music.ui.theme.LocalAvaExtras

/**
 * Opens the user's file manager so they can tap a song and pick پژواک with
 * «همیشه». Tries the known file managers (MIUI, Samsung, Google, AOSP) and
 * falls back to the system storage screen. Never opens useless App-info pages.
 */
fun openFileManager(context: Context): Boolean {
    val candidates = listOf(
        "com.android.fileexplorer" to "com.android.fileexplorer.FileExplorerTabActivity", // MIUI
        "com.mi.android.globalFileexplorer" to "com.android.fileexplorer.FileExplorerTabActivity", // MIUI global
        "com.sec.android.app.myfiles" to "com.sec.android.app.myfiles.common.MainActivity", // Samsung
        "com.google.android.apps.nbu.files" to "com.google.android.apps.nbu.files.home.HomeActivity", // Files by Google
        "com.android.documentsui" to "com.android.documentsui.files.FilesActivity", // AOSP
    )
    for ((pkg, cls) in candidates) {
        val intent = Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return true
    }
    // launch-by-package fallback
    for (pkg in listOf("com.android.fileexplorer", "com.mi.android.globalFileexplorer", "com.google.android.apps.nbu.files", "com.sec.android.app.myfiles")) {
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null && runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true
    }
    return runCatching {
        context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

/** Opens the system «برنامه‌های پیش‌فرض» list for clearing an old player's defaults. */
fun openDefaultAppsSettings(context: Context): Boolean = runCatching {
    context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

/** First-launch prompt: «پژواک پخش‌کننده پیش‌فرض موسیقی گوشی شما شود؟» */
@Composable
fun DefaultPlayerPromptDialog(onConfirm: () -> Unit, onDecline: () -> Unit) {
    val extras = LocalAvaExtras.current
    AvaDialog(
        onDismiss = onDecline,
        title = "پخش‌کننده پیش‌فرض موسیقی",
        confirmText = "بله، راهنما را نشان بده",
        onConfirm = onConfirm,
        dismissText = "نه، بعداً",
    ) {
        Column {
            Text(
                "پژواک پخش‌کننده پیش‌فرض موسیقی گوشی شما شود؟",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "با این کار، آهنگ‌هایی که از مدیریت فایل یا برنامه‌های دیگر باز می‌کنید، مستقیم در پژواک پخش می‌شوند. اگر رد کنید، این پیام دیگر خودکار نشان داده نمی‌شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = extras.textDim,
            )
        }
    }
}

/**
 * Practical Persian guide (works on MIUI): open the file manager, tap a song,
 * choose پژواک, tap «همیشه». Plus how to clear a previous player's defaults.
 */
@Composable
fun DefaultPlayerStepsDialog(onOpenFileManager: () -> Unit, onDismiss: () -> Unit) {
    val extras = LocalAvaExtras.current
    val context = androidx.compose.ui.platform.LocalContext.current
    AvaDialog(
        onDismiss = onDismiss,
        title = "پیش‌فرض کردن پژواک",
        confirmText = "باز کردن مدیریت فایل",
        onConfirm = onOpenFileManager,
        dismissText = "بعداً",
    ) {
        Column {
            Text("روش ساده (روی همه گوشی‌ها، از جمله شیائومی):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("۱. دکمه «باز کردن مدیریت فایل» را بزنید.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text("۲. روی یک آهنگ بزنید تا باز شود.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text("۳. در فهرست برنامه‌ها، «پژواک» را انتخاب کنید.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text("۴. گزینه «همیشه» را بزنید — تمام! از این به بعد همه آهنگ‌ها در پژواک باز می‌شوند.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Text("اگر آهنگ‌ها هنوز در پخش‌کننده قبلی باز می‌شوند:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "باید پیش‌فرض قبلی را پاک کنید: تنظیمات گوشی ← برنامه‌ها ← مدیریت برنامه‌ها ← پخش‌کننده قبلی ← «پاک کردن پیش‌فرض‌ها» (Clear defaults). یا از فهرست «برنامه‌های پیش‌فرض» تنظیمات، بخش موسیقی را پاک کنید.",
                style = MaterialTheme.typography.bodyMedium, color = extras.textDim,
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { openDefaultAppsSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("باز کردن «برنامه‌های پیش‌فرض» گوشی", color = MaterialTheme.colorScheme.primary)
            }
            Text(
                "هر زمان بخواهید، این راهنما از تنظیمات پژواک دوباره در دسترس است.",
                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
            )
        }
    }
}
