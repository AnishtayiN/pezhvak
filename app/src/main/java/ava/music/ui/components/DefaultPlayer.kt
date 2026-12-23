package ava.music.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ava.music.ui.theme.LocalAvaExtras

/**
 * Opens the best available system screen for making پژواک the default app
 * for audio files: "Open by default" (API 31+), then the default-apps list,
 * then the app details page. Never crashes if a screen is missing.
 */
fun openDefaultPlayerSettings(context: Context) {
    val pkgUri = Uri.fromParts("package", context.packageName, null)
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkgUri))
        }
        add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
    }
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

/** First-launch prompt: «پژواک پخش‌کننده پیش‌فرض موسیقی گوشی شما شود؟» */
@Composable
fun DefaultPlayerPromptDialog(onConfirm: () -> Unit, onDecline: () -> Unit) {
    val extras = LocalAvaExtras.current
    AvaDialog(
        onDismiss = onDecline,
        title = "پخش‌کننده پیش‌فرض موسیقی",
        confirmText = "تأیید",
        onConfirm = onConfirm,
        dismissText = "رد",
    ) {
        Column {
            Text(
                "پژواک پخش‌کننده پیش‌فرض موسیقی گوشی شما شود؟",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "با این کار، آهنگ‌هایی که از مدیریت فایل یا برنامه‌های دیگر باز می‌کنید، مستقیم در پژواک پخش می‌شوند.",
                style = MaterialTheme.typography.bodyMedium,
                color = extras.textDim,
            )
        }
    }
}

/** Short Persian steps shown before opening the system settings screen. */
@Composable
fun DefaultPlayerStepsDialog(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val extras = LocalAvaExtras.current
    AvaDialog(
        onDismiss = onDismiss,
        title = "تنظیم پژواک به‌عنوان پیش‌فرض",
        confirmText = "باز کردن تنظیمات",
        onConfirm = onOpenSettings,
        dismissText = "بعداً",
    ) {
        Column {
            Text("۱. صفحه تنظیمات گوشی باز می‌شود.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "۲. گزینه «باز کردن به‌طور پیش‌فرض» (Open by default) را انتخاب کنید.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "۳. پژواک را برای باز کردن فایل‌های صوتی فعال کنید؛ یا هنگام باز کردن یک آهنگ، پژواک را با گزینه «همیشه» انتخاب کنید.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "هر زمان بخواهید می‌توانید این گزینه را از تنظیمات پژواک دوباره باز کنید.",
                style = MaterialTheme.typography.bodySmall,
                color = extras.textDim,
            )
        }
    }
}