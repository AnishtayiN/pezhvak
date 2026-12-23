package ava.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import ava.music.data.ThemeMode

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
)

val LocalAvaExtras: ProvidableCompositionLocal<AvaExtras> =
    staticCompositionLocalOf { error("AvaExtras not provided") }

@Composable
private fun animColor(target: Color): Color =
    animateColorAsState(target, tween(450), label = "themeColor").value

/**
 * Theme colors are animated, so switching dark/light crossfades the whole app
 * smoothly without rebuilding the navigation tree.
 */
@Composable
fun AvaTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val bg = animColor(if (dark) InkBg else PaperBg)
    val bg2 = animColor(if (dark) InkBg2 else PaperBg2)
    val surfaceVar = animColor(if (dark) InkSurfaceVar else PaperSurfaceVar)
    val text = animColor(if (dark) InkText else PaperText)
    val textDim = animColor(if (dark) InkTextDim else PaperTextDim)
    val glass = animColor(if (dark) InkGlass else PaperGlass)
    val glassStrong = animColor(if (dark) InkGlassStrong else PaperGlassStrong)
    val border = animColor(if (dark) InkBorder else PaperBorder)
    val violet = animColor(if (dark) VioletSoft else VioletDeep)
    val accentA = animColor(if (dark) Violet else VioletDeep)
    val accentB = animColor(if (dark) Pink else PinkDeep)
    val accentC = animColor(if (dark) Blue else BlueDeep)
    val secondary = animColor(if (dark) Pink else PinkDeep)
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
    )

    val scheme = if (dark) {
        darkColorScheme(
            primary = violet,
            onPrimary = Color(0xFF1E1033),
            primaryContainer = VioletDeep,
            onPrimaryContainer = Color(0xFFEDE9FE),
            secondary = secondary,
            onSecondary = Color.White,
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
            primary = violet,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE9FE),
            onPrimaryContainer = Color(0xFF3B0F80),
            secondary = secondary,
            onSecondary = Color.White,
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

    CompositionLocalProvider(LocalAvaExtras provides extras) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AvaTypography,
            content = content,
        )
    }
}