package ava.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ava.music.data.ThemeSpec
import ava.music.data.ensureContrast

@Immutable
data class AvaExtras(
    val gradient: Brush,
    val triGradient: Brush,
    val gradientColors: List<Color>,
    val glass: Color,
    val glassStrong: Color,
    val border: Color,
    val textDim: Color,
    val bg2: Color,
    val isDark: Boolean,
    // v6.1 theme system
    val cornerScale: Float = 1f,   // multiplies every card corner
    val glow: Float = 0.7f,        // ambient/shadow strength
    val bgStyle: Int = 0,          // 0 aurora / 1 solid / 2 blurred cover / 3 photo
    val bgBlur: Float = 0.6f,
    val bgDarken: Float = 0.55f,
    val bgPhoto: String = "",
    val visCover: Boolean = true,
    val miniStyle: Int = 0,
    val navStyle: Int = 0,
)

val LocalAvaExtras: ProvidableCompositionLocal<AvaExtras> =
    staticCompositionLocalOf { error("AvaExtras not provided") }

@Composable
private fun animColor(target: Color): Color =
    animateColorAsState(target, tween(450), label = "themeColor").value

/** Typography scaled by the theme's font-size setting. */
fun scaledTypography(scale: Float): Typography {
    if (scale == 1f) return AvaTypography
    val base = AvaTypography
    fun s(v: androidx.compose.ui.unit.TextUnit) =
        if (v.isSp) v * scale else v
    return base.copy(
        displaySmall = base.displaySmall.copy(fontSize = s(base.displaySmall.fontSize), lineHeight = s(base.displaySmall.lineHeight)),
        headlineMedium = base.headlineMedium.copy(fontSize = s(base.headlineMedium.fontSize), lineHeight = s(base.headlineMedium.lineHeight)),
        headlineSmall = base.headlineSmall.copy(fontSize = s(base.headlineSmall.fontSize), lineHeight = s(base.headlineSmall.lineHeight)),
        titleLarge = base.titleLarge.copy(fontSize = s(base.titleLarge.fontSize), lineHeight = s(base.titleLarge.lineHeight)),
        titleMedium = base.titleMedium.copy(fontSize = s(base.titleMedium.fontSize), lineHeight = s(base.titleMedium.lineHeight)),
        titleSmall = base.titleSmall.copy(fontSize = s(base.titleSmall.fontSize), lineHeight = s(base.titleSmall.lineHeight)),
        bodyLarge = base.bodyLarge.copy(fontSize = s(base.bodyLarge.fontSize), lineHeight = s(base.bodyLarge.lineHeight)),
        bodyMedium = base.bodyMedium.copy(fontSize = s(base.bodyMedium.fontSize), lineHeight = s(base.bodyMedium.lineHeight)),
        bodySmall = base.bodySmall.copy(fontSize = s(base.bodySmall.fontSize), lineHeight = s(base.bodySmall.lineHeight)),
        labelLarge = base.labelLarge.copy(fontSize = s(base.labelLarge.fontSize), lineHeight = s(base.labelLarge.lineHeight)),
        labelMedium = base.labelMedium.copy(fontSize = s(base.labelMedium.fontSize), lineHeight = s(base.labelMedium.lineHeight)),
        labelSmall = base.labelSmall.copy(fontSize = s(base.labelSmall.fontSize), lineHeight = s(base.labelSmall.lineHeight)),
    )
}

private val androidx.compose.ui.unit.TextUnit.isSp: Boolean
    get() = this.type == androidx.compose.ui.unit.TextUnitType.Sp

/**
 * The whole app theme, driven by a [ThemeSpec] (preset or custom).
 * Colors are animated, so applying a theme crossfades the entire app
 * smoothly without rebuilding the navigation tree. Text contrast is
 * auto-guarded so any custom palette stays readable.
 */
@Composable
fun AvaTheme(spec: ThemeSpec, content: @Composable () -> Unit) {
    val dark = spec.dark

    val bg = animColor(Color(spec.bg))
    val bg2 = animColor(Color(spec.bg2))
    val surfaceVar = animColor(Color(spec.surface))
    val rawText = Color(ensureContrast(spec.text, spec.bg))
    val rawDim = Color(ensureContrast(spec.textDim, spec.bg).let {
        // dim text needs at least 3:1; blend toward main text if too close to bg
        it
    })
    val text = animColor(rawText)
    val textDim = animColor(rawDim)

    val glassAlpha = if (dark) 0.04f + spec.glass * 0.22f else 0.45f + spec.glass * 0.5f
    val glassBase = if (dark) Color.White else Color.White
    val glass = animColor(glassBase.copy(alpha = glassAlpha))
    val glassStrong = animColor(glassBase.copy(alpha = (glassAlpha * 1.7f).coerceAtMost(0.96f)))
    val border = animColor((if (dark) Color.White else Color(spec.text)).copy(alpha = if (dark) 0.13f else 0.08f))

    val accentA = animColor(Color(spec.primary))
    val accentB = animColor(Color(spec.accent))
    val accentC = animColor(Color(spec.accent2))
    val error = animColor(if (dark) ErrorSoft else ErrorDeep)

    val extras = AvaExtras(
        gradient = Brush.linearGradient(listOf(accentA, accentB)),
        triGradient = Brush.linearGradient(listOf(accentA, accentB, accentC)),
        gradientColors = listOf(accentA, accentB, accentC),
        glass = glass,
        glassStrong = glassStrong,
        border = border,
        textDim = textDim,
        bg2 = bg2,
        isDark = dark,
        cornerScale = spec.corner / 24f,
        glow = spec.glow,
        bgStyle = spec.bgStyle,
        bgBlur = spec.bgBlur,
        bgDarken = spec.bgDarken,
        bgPhoto = spec.photo,
        visCover = spec.visCover,
        miniStyle = spec.miniStyle,
        navStyle = spec.navStyle,
    )

    val onPrimary = Color(ensureContrast(if (dark) 0xFF1E1033L else 0xFFFFFFFFL, spec.primary))

    val scheme = if (dark) {
        darkColorScheme(
            primary = accentA,
            onPrimary = onPrimary,
            primaryContainer = Color(spec.surface),
            onPrimaryContainer = text,
            secondary = accentB,
            onSecondary = Color(ensureContrast(0xFFFFFFFFL, spec.accent)),
            background = bg,
            onBackground = text,
            surface = bg2,
            onSurface = text,
            surfaceVariant = surfaceVar,
            onSurfaceVariant = textDim,
            surfaceContainer = bg2,
            surfaceContainerHigh = bg2,
            surfaceContainerHighest = surfaceVar,
            outline = border,
            error = error,
            onError = Color(0xFF33060D),
        )
    } else {
        lightColorScheme(
            primary = accentA,
            onPrimary = onPrimary,
            primaryContainer = Color(spec.surface),
            onPrimaryContainer = Color(ensureContrast(spec.text, spec.surface)),
            secondary = accentB,
            onSecondary = Color(ensureContrast(0xFFFFFFFFL, spec.accent)),
            background = bg,
            onBackground = text,
            surface = bg2,
            onSurface = text,
            surfaceVariant = surfaceVar,
            onSurfaceVariant = textDim,
            surfaceContainer = bg2,
            surfaceContainerHigh = bg2,
            surfaceContainerHighest = surfaceVar,
            outline = border,
            error = error,
            onError = Color.White,
        )
    }

    val typography = remember(spec.fontScale) { scaledTypography(spec.fontScale) }

    CompositionLocalProvider(LocalAvaExtras provides extras) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            content = content,
        )
    }
}
