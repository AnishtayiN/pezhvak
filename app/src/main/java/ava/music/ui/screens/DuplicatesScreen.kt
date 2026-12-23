package ava.music.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.SmartPlaylists
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.AvaDialog
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GlassCard
import ava.music.ui.components.GradientButton
import ava.music.ui.components.GradientIconBadge
import ava.music.ui.theme.LocalAvaExtras
import ava.music.util.Format
import ava.music.util.MediaDeleter

/** Duplicate review: user picks, confirms, system consents. Never auto-deletes. */
@Composable
fun DuplicatesScreen(vm: AppViewModel, bottomPadding: Dp, onBack: () -> Unit) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current
    val context = LocalContext.current
    val groups = remember(songs) { SmartPlaylists.duplicates(songs) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            vm.notify("آهنگ‌های انتخاب‌شده حذف شدند")
            selected = emptySet()
            vm.rescan()
        }
    }

    fun doDelete() {
        val targets = songs.filter { it.id in selected }
        if (targets.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 30) {
            val pi = MediaDeleter.deleteRequest(context, targets)
            if (pi != null) {
                runCatching { deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()) }
            } else vm.notify("درخواست حذف ممکن نشد")
        } else {
            val n = MediaDeleter.deleteDirect(context, targets)
            vm.notify("${Format.count(n)} آهنگ حذف شد")
            selected = emptySet()
            vm.rescan()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 22.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
            GradientIconBadge(Icons.Rounded.ContentCopy, size = 40.dp, corner = 13.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("آهنگ‌های تکراری", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${Format.count(groups.size)} گروه مشکوک • انتخاب با شما، حذف با تأیید شما",
                    style = MaterialTheme.typography.bodySmall, color = extras.textDim,
                )
            }
        }
        if (selected.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                GradientButton("حذف ${Format.count(selected.size)} مورد", { confirmDelete = true })
            }
        }
        if (groups.isEmpty()) {
            EmptyState(Icons.Rounded.ContentCopy, "تکراری پیدا نشد", "کتابخانه شما تمیز است!")
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(groups, key = { it.first().id }) { group ->
                    GlassCard(Modifier.fillMaxWidth().padding(vertical = 6.dp), corner = 20.dp) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                "${group.first().title} — ${group.first().artist}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(6.dp))
                            group.forEach { song ->
                                val checked = song.id in selected
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        selected = if (checked) selected - song.id else selected + song.id
                                    }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        null, Modifier.size(20.dp),
                                        tint = if (checked) MaterialTheme.colorScheme.error else extras.textDim,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            song.path.substringAfterLast('/').ifEmpty { song.title },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            Format.duration(song.durationMs),
                                            style = MaterialTheme.typography.labelSmall, color = extras.textDim,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(bottomPadding)) }
            }
        }
    }

    if (confirmDelete) {
        AvaDialog(
            onDismiss = { confirmDelete = false },
            title = "حذف آهنگ‌های انتخاب‌شده",
            confirmText = "حذف کن",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = { confirmDelete = false; doDelete() },
            dismissText = "انصراف",
        ) {
            Text("${Format.count(selected.size)} آهنگ برای همیشه از دستگاه حذف شوند؟ این کار قابل بازگشت نیست.")
        }
    }
}