package ava.music.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ava.music.R
import ava.music.ui.theme.LocalAvaExtras

/**
 * The پژواک identity mark: equalizer bars forming an abstract «پ» inside a
 * glowing glass squircle. Used in the home header, permission screen,
 * empty/loading states and the About section.
 */
@Composable
fun PezhvakLogo(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    glow: Boolean = true,
) {
    val extras = LocalAvaExtras.current
    Box(
        modifier
            .size(size)
            .then(
                if (glow) Modifier.shadow(
                    elevation = size * 0.22f,
                    shape = RoundedCornerShape(size * 0.24f),
                    ambientColor = extras.gradientColors[0],
                    spotColor = extras.gradientColors[1],
                ) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.pezhvak_logo),
            contentDescription = "پژواک",
            modifier = Modifier.size(size),
        )
    }
}