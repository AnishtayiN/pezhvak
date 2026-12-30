package ava.music.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ava.music.ui.theme.LocalAvaExtras

/** Smooth premium press feedback: subtle scale-down while pressed. */
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(120), label = "press")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Mirrors a direction icon for the RTL Persian UI: «بعدی» points LEFT,
 * «قبلی» points RIGHT (the app is always RTL).
 */
fun Modifier.rtlMirror(): Modifier = this.scale(scaleX = -1f, scaleY = 1f)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    strong: Boolean = false,
    glowBorder: Brush? = null,
    background: Brush? = null,
    content: @Composable () -> Unit,
) {
    val extras = LocalAvaExtras.current
    val radius = corner * extras.cornerScale
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(if (strong) extras.glassStrong else extras.glass)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .then(
                // Frosted depth: a faint top-light sheen on strong glass (dark theme).
                if (strong && extras.isDark) Modifier.background(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.065f), Color.Transparent))
                ) else Modifier
            )
            .then(
                if (glowBorder != null) Modifier.border(1.4.dp, glowBorder, RoundedCornerShape(radius))
                else Modifier.border(1.dp, extras.border, RoundedCornerShape(radius))
            )
    ) { content() }
}

@Composable
fun GradientIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    corner: Dp = 14.dp,
    brush: Brush? = null,
) {
    val extras = LocalAvaExtras.current
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(brush ?: extras.gradient),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(size * 0.5f), tint = Color.White)
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val extras = LocalAvaExtras.current
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.pressScale(interaction),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(),
        interactionSource = interaction,
        elevation = null,
    ) {
        Box(
            Modifier
                .background(extras.gradient, RoundedCornerShape(18.dp))
                .padding(horizontal = 22.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, Modifier.size(19.dp), tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                }
                Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
    }
}

/** Standard dialog with guaranteed readable contrast in both themes. */
@Composable
fun AvaDialog(
    onDismiss: () -> Unit,
    title: String,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmColor: Color? = null,
    dismissText: String = "بستن",
    content: @Composable () -> Unit,
) {
    val extras = LocalAvaExtras.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = extras.bg2,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { content() },
        confirmButton = {
            if (confirmText != null && onConfirm != null) {
                androidx.compose.material3.TextButton(onClick = onConfirm) {
                    Text(confirmText, color = confirmColor ?: MaterialTheme.colorScheme.primary)
                }
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(dismissText, color = extras.textDim)
            }
        },
    )
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val extras = LocalAvaExtras.current
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            // layered gradient illustration around the پژواک identity mark
            Box(
                Modifier.size(132.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(extras.gradientColors[0].copy(alpha = 0.14f), Color.Transparent)))
            )
            Box(
                Modifier.size(104.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(extras.gradientColors[1].copy(alpha = 0.16f), Color.Transparent)))
            )
            Box(contentAlignment = Alignment.BottomEnd) {
                PezhvakLogo(size = 84.dp)
                GradientIconBadge(icon, size = 32.dp, corner = 11.dp)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = extras.textDim,
            textAlign = TextAlign.Center,
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            GradientButton(actionText, onAction)
        }
    }
}

@Composable
fun LoadingState(text: String, modifier: Modifier = Modifier) {
    val extras = LocalAvaExtras.current
    val transition = rememberInfiniteTransition(label = "loading")
    val pulse by transition.animateFloat(
        initialValue = 0.8f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "pulse",
    )
    val alpha by transition.animateFloat(
        initialValue = 0.5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "alpha",
    )
    Column(
        modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.scale(pulse).size(104.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(extras.gradientColors[0].copy(alpha = 0.20f), Color.Transparent)))
            )
            Box(
                Modifier.size(84.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(extras.gradientColors[1].copy(alpha = 0.18f), Color.Transparent)))
            )
            PezhvakLogo(size = 64.dp, modifier = Modifier.graphicsLayer { this.alpha = alpha })
        }
        Spacer(Modifier.height(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = extras.textDim)
    }
}