package ava.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ava.music.data.Song
import ava.music.ui.AppViewModel
import ava.music.ui.components.EmptyState
import ava.music.ui.components.GlassCard
import ava.music.ui.components.SongRow
import ava.music.ui.theme.LocalAvaExtras

@Composable
fun SearchScreen(vm: AppViewModel, bottomPadding: Dp, onMore: (Song) -> Unit, onOpenArtist: (String) -> Unit = {}) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val playerUi by vm.playerUi.collectAsStateWithLifecycle()
    val artColors by vm.artColors.collectAsStateWithLifecycle()
    val recentSearches by vm.recentSearches.collectAsStateWithLifecycle()
    val trending by vm.trendingArtists.collectAsStateWithLifecycle()
    val coverRev by vm.coverRev.collectAsStateWithLifecycle()
    val extras = LocalAvaExtras.current

    Column(Modifier.fillMaxSize()) {
        Text(
            "جست‌وجو",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 22.dp, top = 16.dp, bottom = 10.dp),
        )
        TextField(
            value = query,
            onValueChange = { vm.setSearchQuery(it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("نام آهنگ، خواننده یا آلبوم…", color = extras.textDim) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { vm.setSearchQuery("") }) {
                        Icon(Icons.Rounded.Close, "پاک کردن", Modifier.size(19.dp), tint = extras.textDim)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(19.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = extras.glassStrong,
                unfocusedContainerColor = extras.glass,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            ),
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.recordSearch(query) }),
        )
        Spacer(Modifier.height(10.dp))
        when {
            query.isBlank() -> {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                ) {
                    if (recentSearches.isNotEmpty()) {
                        item(key = "recentHead") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.History, null, Modifier.size(16.dp), tint = extras.textDim)
                                Spacer(Modifier.width(6.dp))
                                Text("جست‌وجوهای اخیر", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = { vm.library.clearSearches() }) {
                                    Text("پاک کردن", style = MaterialTheme.typography.labelSmall, color = extras.textDim)
                                }
                            }
                        }
                        item(key = "recentChips") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(recentSearches, key = { it }) { q ->
                                    SearchChip(q) { vm.setSearchQuery(q) }
                                }
                            }
                        }
                    }
                    if (trending.isNotEmpty()) {
                        item(key = "trendHead") {
                            Row(
                                Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.TrendingUp, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text("خواننده‌های پرطرفدار کتابخانه", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        item(key = "trendChips") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(trending, key = { it }) { artist ->
                                    SearchChip(artist) { onOpenArtist(artist) }
                                }
                            }
                        }
                    }
                    item(key = "hint") {
                        EmptyState(
                            Icons.Rounded.TravelExplore,
                            "دنبال چه می‌گردی؟",
                            "نام آهنگ یا خواننده را بنویس تا در کتابخانه‌ات پیدایش کنیم.",
                        )
                    }
                }
            }
            results.isEmpty() -> EmptyState(
                Icons.Rounded.Search,
                "چیزی پیدا نشد",
                "با املای دیگری امتحان کن یا نام خواننده را جست‌وجو کن.",
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            ) {
                itemsIndexed(results, key = { _, s -> s.id }) { index, song ->
                    val alpha = remember(song.id) { Animatable(0f) }
                    LaunchedEffect(song.id) {
                        alpha.animateTo(1f, tween(300, delayMillis = (index.coerceAtMost(8)) * 26))
                    }
                    Box(Modifier.graphicsLayer { this.alpha = alpha.value }.animateItem()) {
                        SongRow(
                            song = song,
                            isCurrent = playerUi.mediaId == song.id.toString(),
                            isPlaying = playerUi.isPlaying,
                            glowColor = artColors.primary,
                            onClick = {
                                vm.recordSearch(query)
                                vm.playSongs(results, index)
                            },
                            onMore = { onMore(song) },
                            coverRev = coverRev,
                        )
                    }
                }
                item(key = "pad") { Spacer(Modifier.height(bottomPadding)) }
            }
        }
    }
}

@Composable
private fun SearchChip(label: String, onClick: () -> Unit) {
    GlassCard(Modifier.clip(RoundedCornerShape(15.dp)).clickable { onClick() }, corner = 15.dp) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            maxLines = 1,
        )
    }
}