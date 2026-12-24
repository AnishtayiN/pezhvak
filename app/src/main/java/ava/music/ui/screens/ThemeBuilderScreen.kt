package ava.music.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.CoverStore
import ava.music.data.ThemeSpec
import ava.music.data.contrastRatio
import ava.music.ui.AppViewModel
import ava.music.ui.components.ColorPickerDialog
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.components.argbToCompose
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «تم دلخواه من» — full theme builder with live preview. */
@Composable
fun ThemeBuilderScreen(
    vm: AppViewModel,
    themeId: String, // "new" or existing custom id
    bottomPadding: Dp,
    onBack: () -> Unit,
) {
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember {
        mutableStateOf(
            if (themeId == "new") ThemeSpec.PEZHVAK.copy(
                id = "custom_${System.currentTimeMillis()}",
                name = "تم دلخواه من",
            ) else vm.themes.resolve(themeId).let {
                if (ThemeSpec.preset(it.id) != null) it.copy(id = "custom_${System.currentTimeMillis()}", name = it.name + " (دلخواه)") else it
            }
        )
    }
    var pickerFor by remember { mutableStateOf<String?>(null) } // which color is being picked

    // Palette from the current cover for quick picking
    val coverPalette by produceState<List<Long>>(emptyList(), vm.currentSong?.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val song = vm.currentSong ?: return@runCatching emptyList<Long>()
                val bmp = CoverStore.decodeSafe(context, vm.covers.effectiveArtwork(song), 64) ?: return@runCatching emptyList<Long>()
                val p = androidx.palette.graphics.Palette.from(bmp).generate()
                listOfNotNull(p.vibrantSwatch, p.darkVibrantSwatch, p.lightVibrantSwatch, p.mutedSwatch, p.dominantSwatch)
                    .map { 0xFF000000L or it.rgb.toLong().and(0xFFFFFF) }.distinct()
            }.getOrDefault(emptyList())
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(Dispatchers.IO) {
                CoverStore.decodeSafe(context, uri, 1080)?.let { bmp ->
                    vm.themes.savePhoto(bmp).also { bmp.recycle() }
                }
            }
            if (name != null) draft = draft.copy(photo = name, bgStyle = 3)
            else vm.notify("خواندن عکس ممکن نشد")
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.Palette, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Text("تم دلخواه من", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))

        // ---- LIVE PREVIEW ----
        ThemePreview(draft)
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = draft.name,
            onValueChange = { draft = draft.copy(name = it) },
            singleLine = true,
            label = { Text("نام تم") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(12.dp))

        // ---- COLORS ----
        BuilderCard("رنگ‌ها") {
            ColorRow("رنگ اصلی", draft.primary) { pickerFor = "primary" }
            ColorRow("رنگ تأکید", draft.accent) { pickerFor = "accent" }
            ColorRow("رنگ سوم گرادیان", draft.accent2) { pickerFor = "accent2" }
            ColorRow("پس‌زمینه", draft.bg) { pickerFor = "bg" }
            ColorRow("پس‌زمینه کارت‌ها", draft.bg2) { pickerFor = "bg2" }
            ColorRow("رنگ متن", draft.text) { pickerFor = "text" }
            ColorRow("متن کم‌رنگ", draft.textDim) { pickerFor = "textDim" }
            if (contrastRatio(draft.text, draft.bg) < 4.5) {
                Text(
                    "کنتراست متن کم است؛ هنگام اعمال، رنگ متن به‌صورت خودکار خوانا می‌شود.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            SwitchRow("تم تیره", draft.dark) { draft = draft.copy(dark = it) }
        }
        Spacer(Modifier.height(12.dp))

        // ---- BACKGROUND ----
        BuilderCard("پس‌زمینه برنامه") {
            ChipRow(
                listOf("شفق متحرک", "ساده", "کاور محو", "عکس دلخواه"),
                draft.bgStyle,
            ) { draft = draft.copy(bgStyle = it) }
            if (draft.bgStyle == 3) {
                Spacer(Modifier.height(8.dp))
                GradientButton(if (draft.photo.isEmpty()) "انتخاب عکس از گالری" else "تغییر عکس", {
                    runCatching { photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }, icon = Icons.Rounded.Image)
            }
            if (draft.bgStyle == 2 || draft.bgStyle == 3) {
                SliderRow("محو کردن", draft.bgBlur) { draft = draft.copy(bgBlur = it) }
                SliderRow("تیره کردن", draft.bgDarken) { draft = draft.copy(bgDarken = it) }
            }
        }
        Spacer(Modifier.height(12.dp))

        // ---- GLASS / SHAPE / GLOW / FONT ----
        BuilderCard("شیشه، گردی، درخشش و فونت") {
            SliderRow("شفافیت شیشه", draft.glass) { draft = draft.copy(glass = it) }
            SliderRow("گردی گوشه‌ها", (draft.corner - 8) / 24f) { draft = draft.copy(corner = 8 + (it * 24).toInt()) }
            SliderRow("درخشش", draft.glow) { draft = draft.copy(glow = it) }
            SliderRow("اندازه فونت", (draft.fontScale - 0.85f) / 0.45f) { draft = draft.copy(fontScale = 0.85f + it * 0.45f) }
        }
        Spacer(Modifier.height(12.dp))

        // ---- VISUALIZER / COVER / MINI / NAV ----
        BuilderCard("ویژوالایزر و رنگ کاور") {
            ChipRow(listOf("میله‌ای", "موج", "دایره"), draft.visStyle) { draft = draft.copy(visStyle = it) }
            SwitchRow("ویژوالایزر هم‌رنگ کاور", draft.visCover) { draft = draft.copy(visCover = it) }
            SwitchRow("رنگ‌های پویا از کاور آهنگ", draft.coverBlend) { draft = draft.copy(coverBlend = it) }
        }
        Spacer(Modifier.height(12.dp))
        BuilderCard("مینی‌پلیر و نویگیشن") {
            Text("مینی‌پلیر", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
            ChipRow(listOf("شیشه‌ای", "گرادیانی"), draft.miniStyle) { draft = draft.copy(miniStyle = it) }
            Spacer(Modifier.height(6.dp))
            Text("نویگیشن", style = MaterialTheme.typography.labelMedium, color = extras.textDim)
            ChipRow(listOf("شیشه‌ای", "تو‌پر"), draft.navStyle) { draft = draft.copy(navStyle = it) }
        }
        Spacer(Modifier.height(16.dp))

        GradientButton("ذخیره و اعمال تم", {
            if (draft.name.isBlank()) { vm.notify("برای تم یک نام بگذارید"); return@GradientButton }
            vm.themes.save(draft)
            vm.applyTheme(draft.id)
            vm.notify("تم ذخیره و اعمال شد")
            onBack()
        }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Check)
        Spacer(Modifier.height(bottomPadding + 16.dp))
    }

    pickerFor?.let { key ->
        val initial = when (key) {
            "primary" -> draft.primary; "accent" -> draft.accent; "accent2" -> draft.accent2
            "bg" -> draft.bg; "bg2" -> draft.bg2; "text" -> draft.text; else -> draft.textDim
        }
        ColorPickerDialog(
            title = "انتخاب رنگ",
            initial = initial,
            palette = coverPalette,
            onPick = { c ->
                draft = when (key) {
                    "primary" -> draft.copy(primary = c); "accent" -> draft.copy(accent = c)
                    "accent2" -> draft.copy(accent2 = c); "bg" -> draft.copy(bg = c)
                    "bg2" -> draft.copy(bg2 = c); "text" -> draft.copy(text = c)
                    else -> draft.copy(textDim = c)
                }
                pickerFor = null
            },
            onDismiss = { pickerFor = null },
        )
    }
}

/** Live mock of home + mini player + nav, rendered with the draft theme. */
@Composable
private fun ThemePreview(t: ThemeSpec) {
    val corner = (t.corner * 0.8f).dp
    Box(
        Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp))
            .background(argbToCompose(t.bg))
            .border(1.dp, Brush.linearGradient(listOf(argbToCompose(t.primary), argbToCompose(t.accent))), RoundedCornerShape(22.dp))
    ) {
        if (t.bgStyle == 0) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(argbToCompose(t.primary).copy(alpha = 0.35f * (0.4f + t.glow)), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(500f, 40f), radius = 500f,
                    )
                )
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        listOf(argbToCompose(t.accent).copy(alpha = 0.3f * (0.4f + t.glow)), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(80f, 300f), radius = 450f,
                    )
                )
            )
        }
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Text(
                "پژواک",
                style = MaterialTheme.typography.titleMedium.copy(
                    brush = Brush.linearGradient(listOf(argbToCompose(t.primary), argbToCompose(t.accent), argbToCompose(t.accent2))),
                    fontSize = MaterialTheme.typography.titleMedium.fontSize * t.fontScale,
                ),
            )
            Spacer(Modifier.height(8.dp))
            // fake song row
            val glassAlpha = if (t.dark) 0.04f + t.glass * 0.22f else 0.45f + t.glass * 0.5f
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(corner))
                    .background(Color.White.copy(alpha = glassAlpha))
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(corner / 2)).background(argbToCompose(t.surface)))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Box(Modifier.width(90.dp).height(8.dp).clip(CircleShape).background(argbToCompose(t.text).copy(alpha = 0.85f)))
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.width(60.dp).height(6.dp).clip(CircleShape).background(argbToCompose(t.textDim).copy(alpha = 0.6f)))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // fake mini player
            Box(
                Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(corner))
                    .background(
                        if (t.miniStyle == 1) Brush.linearGradient(listOf(argbToCompose(t.primary).copy(alpha = 0.4f), argbToCompose(t.accent).copy(alpha = 0.3f)))
                        else Brush.linearGradient(listOf(Color.White.copy(alpha = glassAlpha * 1.7f), Color.White.copy(alpha = glassAlpha * 1.7f)))
                    )
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(argbToCompose(t.surface)))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(argbToCompose(t.text).copy(alpha = 0.7f)))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Brush.linearGradient(listOf(argbToCompose(t.primary), argbToCompose(t.accent)))))
                }
            }
            Spacer(Modifier.height(8.dp))
            // fake nav
            Box(
                Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (t.navStyle == 1) argbToCompose(t.bg2) else Color.White.copy(alpha = glassAlpha * 1.7f))
            ) {
                Box(
                    Modifier.fillMaxWidth(0.25f).height(26.dp).padding(3.dp).clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(argbToCompose(t.primary), argbToCompose(t.accent))))
                )
            }
        }
    }
}

@Composable
private fun BuilderCard(title: String, content: @Composable () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun ColorRow(label: String, color: Long, onClick: () -> Unit) {
    val extras = LocalAvaExtras.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 7.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(argbToCompose(color)).border(1.dp, extras.border, RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            "#%06X".format(color and 0xFFFFFF),
            style = MaterialTheme.typography.labelSmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
            color = extras.textDim,
        )
    }
}

@Composable
private fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, label ->
            val active = i == selected
            GlassCard(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { onSelect(i) },
                corner = 12.dp,
                glowBorder = if (active) Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                ) else null,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
    val extras = LocalAvaExtras.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(Format.persianDigits("${(value.coerceIn(0f, 1f) * 100).toInt()}٪"), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
        }
        Slider(value = value.coerceIn(0f, 1f), onValueChange = onChange, valueRange = 0f..1f)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}
