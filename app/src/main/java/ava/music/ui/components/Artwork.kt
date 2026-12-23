package ava.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ava.music.App
import ava.music.R
import ava.music.data.Song
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size

/**
 * Lazy, crash-proof artwork. Custom covers (app-private storage) win over
 * embedded album art. Coil downsamples to [maxPx]; failures fall back to the
 * default art. [coverRev] forces a reload after a cover is set/removed.
 */
@Composable
fun SongArtwork(
    song: Song?,
    modifier: Modifier = Modifier,
    corner: Dp = 14.dp,
    maxPx: Int = 256,
    coverRev: Int = 0,
) {
    val context = LocalContext.current
    val data = remember(song?.id, coverRev) {
        song?.let {
            (context.applicationContext as App).coverStore.songCoverUri(it.id) ?: it.artworkUri
        }
    }
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(data)
                .size(Size(maxPx, maxPx))
                .placeholder(R.drawable.artwork_placeholder)
                .error(R.drawable.artwork_placeholder)
                .fallback(R.drawable.artwork_placeholder)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}