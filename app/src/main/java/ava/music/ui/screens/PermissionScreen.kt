package ava.music.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ava.music.ui.components.AmbientGlow
import ava.music.ui.components.GradientButton
import ava.music.ui.theme.LocalAvaExtras

@Composable
fun PermissionScreen(onRequest: () -> Unit, onOpenSettings: () -> Unit, permanentlyDenied: Boolean) {
    val extras = LocalAvaExtras.current
    val transition = rememberInfiniteTransition(label = "perm")
    val pulse by transition.animateFloat(
        0.94f, 1.06f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "pulse"
    )
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AmbientGlow(playing = true, Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .scale(pulse)
                    .size(120.dp)
                    .shadow(30.dp, CircleShape, ambientColor = extras.gradientColors[0], spotColor = extras.gradientColors[1])
                    .clip(CircleShape)
                    .background(extras.triGradient),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(52.dp), tint = Color.White)
            }
            Spacer(Modifier.height(30.dp))
            Text("دسترسی به موسیقی", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                if (permanentlyDenied)
                    "دسترسی به فایل‌های صوتی رد شده است. آن را از تنظیمات برنامه فعال کنید تا آهنگ‌هایتان نمایش داده شوند."
                else
                    "برای نمایش و پخش آهنگ‌های دستگاه، آوا فقط به فایل‌های صوتی نیاز دارد؛ نه عکس‌ها، نه مخاطبین، نه اینترنت.",
                style = MaterialTheme.typography.bodyLarge,
                color = extras.textDim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            if (permanentlyDenied) {
                GradientButton("باز کردن تنظیمات", onOpenSettings, icon = Icons.Rounded.Settings)
            } else {
                GradientButton("اجازه دسترسی", onRequest, icon = Icons.Rounded.LibraryMusic)
            }
        }
    }
}