package ava.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.ui.AppViewModel
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GlassCard
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format

/** Live play queue: tap to play, drag the handle to reorder, swipe to remove. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit) {
    val queue by vm.queue.collectAsStateWithLifecycle()
    val ui by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val rowPx = with(LocalDensity.current) { 74.dp.toPx() }
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val latestQueue by rememberUpdatedState(queue)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 22.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            Column(Modifier.weight(1f)) {
                Text("صف پخش", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${Format.count(queue.size)} آهنگ در صف",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
            }
        }
        if (queue.isEmpty()) {
            EmptyState(
                Icons.AutoMirrored.Rounded.QueueMusic,
                "صف پخش خالی است",
                "یک آهنگ پخش کنید یا از منوی هر آهنگ «افزودن به صف» را بزنید.",
            )
        } else {
            // Stable keys across reorders (mediaId + occurrence), so drag gestures survive moves.
            val keys = remember(queue) {
                val seen = HashMap<String, Int>()
                queue.map { e ->
                    val n = seen.getOrDefault(e.mediaId, 0)
                    seen[e.mediaId] = n + 1
                    e.mediaId + "#" + n
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(queue.size, key = { keys[it] }) { i ->
                    val entry = queue[i]
                    val isCurrent = entry.mediaId == ui.mediaId
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value != SwipeToDismissBoxValue.Settled) {
                                vm.removeFromQueue(entry.index)
                                true
                            } else false
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            Box(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                                    .padding(horizontal = 22.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error)
                            }
                        },
                    ) {
                        GlassCard(
                            Modifier.fillMaxWidth(),
                            corner = 20.dp,
                            glowBorder = if (isCurrent) androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(artColors.primary, artColors.primary.copy(alpha = 0.3f))
                            ) else null,
                        ) {
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.playQueueIndex(entry.index) }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.DragHandle, "جابه‌جایی",
                                    Modifier.size(26.dp).pointerInput(entry.mediaId) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { _ -> dragIndex = entry.index; dragAccum = 0f },
                                            onDragEnd = { dragIndex = null },
                                            onDragCancel = { dragIndex = null },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragAccum += dragAmount.y
                                                var idx = dragIndex ?: return@detectDragGesturesAfterLongPress
                                                val last = latestQueue.lastIndex
                                                while (dragAccum > rowPx && idx < last) {
                                                    vm.moveQueueItem(idx, idx + 1); idx++; dragAccum -= rowPx
                                                }
                                                while (dragAccum < -rowPx && idx > 0) {
                                                    vm.moveQueueItem(idx, idx - 1); idx--; dragAccum += rowPx
                                                }
                                                dragIndex = idx
                                            },
                                        )
                                    },
                                    tint = extras.textDim,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) artColors.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        entry.artist,
                                        style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (entry.durationMs > 0) {
                                    Text(Format.duration(entry.durationMs), style = MaterialTheme.typography.labelSmall, color = extras.textDim)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}