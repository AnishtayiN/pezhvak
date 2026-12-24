package ava.music.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Prefs
import ava.music.playback.AudioEffects
import ava.music.ui.AppViewModel
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

/** Beautiful glass equalizer: presets, custom bands, bass, virtualizer, loudness. */
@Composable
fun EqualizerScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit) {
    val extras = LocalAvaExtras.current
    val settings = vm.settings
    val extrasMap by settings.extras.collectAsStateWithLifecycle()
    val info by AudioEffects.info.collectAsStateWithLifecycle()
    val levels by AudioEffects.levels.collectAsStateWithLifecycle()
    val available by AudioEffects.available.collectAsStateWithLifecycle()
    val enabled = settings.extraBool(Prefs.EQ_ENABLED, false)
    val preset = settings.extra(Prefs.EQ_PRESET, "manual")

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.GraphicEq, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Text("اکولایزر", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Switch(
                checked = enabled,
                onCheckedChange = {
                    settings.setExtra(Prefs.EQ_ENABLED, if (it) "1" else "0")
                    AudioEffects.apply(settings)
                },
                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(12.dp))

        if (!available) {
            GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
                Text(
                    "اکولایزر روی این دستگاه پشتیبانی نمی‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
                Column(Modifier.padding(16.dp)) {
                    Text("پیش‌تنظیم‌ها", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("pop", "rock", "classical", "bass", "vocal", "manual")) { key ->
                            val selected = preset == key
                            GlassCard(
                                Modifier.clip(RoundedCornerShape(15.dp)).clickable {
                                    settings.setExtra(Prefs.EQ_PRESET, key)
                                    AudioEffects.apply(settings)
                                },
                                corner = 15.dp,
                                glowBorder = if (selected) androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                                ) else null,
                            ) {
                                Text(
                                    AudioEffects.presetLabelFa(key),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    val eqInfo = info
                    if (eqInfo == null) {
                        Text(
                            if (enabled) "برای فعال‌شدن باندها، پخش یک آهنگ را شروع کنید."
                            else "اکولایزر را روشن کنید و یک آهنگ پخش کنید تا باندها نمایش داده شوند.",
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        )
                    } else {
                        eqInfo.freqsHz.forEachIndexed { band, hz ->
                            var sliderValue by remember(band, levels) {
                                mutableStateOf((levels.getOrNull(band) ?: 0).toFloat())
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (hz >= 1000) "${Format.count(hz / 1000)}k" else Format.count(hz),
                                    style = MaterialTheme.typography.labelSmall, color = extras.textDim,
                                    modifier = Modifier.width(40.dp),
                                )
                                Slider(
                                    value = sliderValue.coerceIn(eqInfo.minMb.toFloat(), eqInfo.maxMb.toFloat()),
                                    onValueChange = { sliderValue = it },
                                    onValueChangeFinished = {
                                        AudioEffects.setBand(band, sliderValue.toInt(), settings)
                                    },
                                    valueRange = eqInfo.minMb.toFloat()..eqInfo.maxMb.toFloat(),
                                    enabled = enabled,
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                                )
                                Text(
                                    Format.persianDigits("${sliderValue.toInt() / 100}"),
                                    style = MaterialTheme.typography.labelSmall, color = extras.textDim,
                                    modifier = Modifier.width(30.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            EffectSlider(
                title = "بیس قوی",
                value = settings.extraInt(Prefs.BASS_BOOST, 0).toFloat(),
                range = 0f..1000f,
                enabled = true,
                onChange = {
                    settings.setExtra(Prefs.BASS_BOOST, it.toInt().toString())
                    AudioEffects.apply(settings)
                },
            )
            Spacer(Modifier.height(12.dp))
            EffectSlider(
                title = "فضاسازی (Virtualizer)",
                value = settings.extraInt(Prefs.VIRTUALIZER, 0).toFloat(),
                range = 0f..1000f,
                enabled = true,
                onChange = {
                    settings.setExtra(Prefs.VIRTUALIZER, it.toInt().toString())
                    AudioEffects.apply(settings)
                },
            )
            Spacer(Modifier.height(12.dp))
            EffectSlider(
                title = "بلندی صدا (Loudness)",
                value = settings.extraInt(Prefs.LOUDNESS, 0).toFloat(),
                range = 0f..3000f,
                enabled = true,
                onChange = {
                    settings.setExtra(Prefs.LOUDNESS, it.toInt().toString())
                    AudioEffects.apply(settings)
                },
            )
        }
        Spacer(Modifier.height(12.dp))
        // ---- Real-time vocal removal (center cut, offline DSP) ----
        GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MicOff, null, Modifier.padding(end = 8.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text("حذف صدای خواننده", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "پردازش زنده و آفلاین؛ صدای وسط (خواننده) کم می‌شود و بیس حفظ می‌شود. خروجی حالت مونو پیدا می‌کند و روی فایل‌های مونو اثری ندارد.",
                            style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                        )
                    }
                    Switch(
                        checked = settings.extraBool(Prefs.VOCAL_CUT, false),
                        onCheckedChange = { vm.setVocalCut(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                    )
                }
                if (settings.extraBool(Prefs.VOCAL_CUT, false)) {
                    val strength = settings.extraInt(Prefs.VOCAL_STRENGTH, 85)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("شدت حذف", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(Format.persianDigits("$strength٪"), style = MaterialTheme.typography.labelMedium, color = extras.textDim)
                    }
                    Slider(
                        value = strength.toFloat(),
                        onValueChange = { vm.setVocalStrength(it.toInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
                    )
                    val song = vm.currentSong
                    if (song != null) {
                        androidx.compose.material3.TextButton(onClick = { vm.saveKaraokeCopy(song) }) {
                            Text("ذخیره نسخه کارائوکه در Music/Pezhvak", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(bottomPadding + 16.dp))
    }
}

@Composable
private fun EffectSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, onChange: (Float) -> Unit) {
    val extras = LocalAvaExtras.current
    GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Equalizer, null, Modifier.padding(end = 8.dp), tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    Format.persianDigits("${(value / range.endInclusive * 100).toInt()}٪"),
                    style = MaterialTheme.typography.labelMedium, color = extras.textDim,
                )
            }
            Slider(
                value = value.coerceIn(range),
                onValueChange = onChange,
                valueRange = range,
                enabled = enabled,
                colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary),
            )
        }
    }
}