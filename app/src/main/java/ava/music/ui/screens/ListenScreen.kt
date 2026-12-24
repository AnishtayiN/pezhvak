package ava.music.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.net.ListenSession
import ava.music.net.QrGen
import ava.music.ui.AppViewModel
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

/** «شنیدن دسته‌جمعی» — host with code/QR, or join a host on the same Wi-Fi. */
@Composable
fun ListenScreen(vm: AppViewModel, bottomPadding: Dp, initialCode: String = "", onBack: () -> Unit) {
    val extras = LocalAvaExtras.current
    val state by vm.listenState.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf(initialCode) }

    // Auto-join when opened from a scanned QR link
    androidx.compose.runtime.LaunchedEffect(initialCode) {
        if (initialCode.isNotBlank() && state.role == 0) vm.joinListen(initialCode)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.Groups, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("شنیدن دسته‌جمعی", style = MaterialTheme.typography.headlineSmall)
                Text("رایگان، روی وای‌فای مشترک — بدون اینترنت و سرور", style = MaterialTheme.typography.bodySmall, color = extras.textDim)
            }
        }
        Spacer(Modifier.height(14.dp))

        when (state.role) {
            0 -> {
                GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                    Column(Modifier.padding(16.dp)) {
                        Text("همه گوشی‌ها باید به یک وای‌فای وصل باشند.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        GradientButton("میزبان می‌شوم", {
                            if (!vm.startListenHost()) vm.notify("اتصال به وای‌فای لازم است")
                        }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Wifi)
                        Spacer(Modifier.height(14.dp))
                        Text("یا کد میزبان را وارد کنید:", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.uppercase() },
                            singleLine = true,
                            placeholder = { Text("XXXXX-XXXXX") },
                            textStyle = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        GradientButton("پیوستن به میزبان", {
                            if (code.isNotBlank()) vm.joinListen(code)
                        }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Groups)
                        if (state.statusFa.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(state.statusFa, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            1 -> {
                GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("کد میزبانی شما", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            state.code,
                            style = MaterialTheme.typography.headlineMedium.copy(textDirection = TextDirection.Ltr),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(12.dp))
                        val qr = remember(state.code) { QrGen.bitmap("pezhvak://listen?c=${state.code}", 420) }
                        qr?.let {
                            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(10.dp)) {
                                Image(it.asImageBitmap(), "QR پیوستن", Modifier.size(200.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "مهمان‌ها کد را وارد کنند یا QR را اسکن کنند.",
                                style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        StatusChip(state.statusFa, state.connected)
                        if (state.trackTitle.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("در حال پخش: ${state.trackTitle}", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "کنترل پخش با شماست؛ آهنگ‌های فهرست خصوصی هرگز به اشتراک گذاشته نمی‌شوند.",
                            style = MaterialTheme.typography.labelSmall, color = extras.textDim,
                        )
                        Spacer(Modifier.height(12.dp))
                        GradientButton("پایان میزبانی", { vm.stopListen() }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            else -> {
                GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        StatusChip(state.statusFa, state.connected)
                        if (state.trackTitle.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("در حال پخش: ${state.trackTitle}", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "پخش با میزبان هم‌گام است (کمتر از ۰٫۳ ثانیه اختلاف). اگر آهنگ را داشته باشید، از کتابخانه خودتان پخش می‌شود؛ وگرنه زنده از میزبان.",
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GradientButton("هم‌گام‌سازی دوباره", { vm.resyncListen() }, icon = Icons.Rounded.Refresh, modifier = Modifier.weight(1f))
                            GradientButton("خروج", { vm.stopListen() }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}

@Composable
private fun StatusChip(text: String, ok: Boolean) {
    val extras = LocalAvaExtras.current
    GlassCard(corner = 14.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (ok) Color(0xFF22C55E) else MaterialTheme.colorScheme.error)
            )
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = extras.textDim)
        }
    }
}
