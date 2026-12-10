package io.github.h1son5633.melo.ui.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassCircleButton
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.onGlassColor

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onAccountClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val home by viewModel.home.collectAsState()
    val account by viewModel.account.collectAsState()
    val sources = viewModel.sources
    val sourceId by viewModel.sourceId.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header", contentType = "header") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Melo", color = onGlassColor(), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(
                        account?.displayName?.let { "你好，$it" } ?: "选择音源，登录后听歌",
                        color = onGlassColor().copy(alpha = 0.65f), fontSize = 14.sp,
                    )
                }
                GlassCircleButton(size = 48.dp, onClick = onAccountClick) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (account?.avatarUrl != null) {
                            AsyncImage(account!!.avatarUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)))
                        } else {
                            Icon(MeloIcons.User, null, tint = onGlassColor(), modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
        item(key = "source-switch", contentType = "switch") {
            GlassSegmented(
                options = sources.map { it.displayName },
                selectedIndex = sources.indexOfFirst { it.id == sourceId }.coerceAtLeast(0),
                onSelect = { viewModel.selectSource(sources[it].id) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val feed = home.feed
        if (home.loading && feed == null) {
            items(4, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
                Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(20.dp))) {
                    Text("加载中…", color = onGlassColor().copy(alpha = 0.4f), modifier = Modifier.padding(16.dp))
                }
            }
        } else if (feed != null) {
            if (feed.playlists.isNotEmpty()) {
                item(key = "playlists-title", contentType = "title") {
                    Text("推荐歌单", color = onGlassColor(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                item(key = "playlists", contentType = "playlists") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(feed.playlists, key = { it.remoteId }, contentType = { "playlist" }) { playlist ->
                            Column(
                                modifier = Modifier.width(140.dp).clickable { onOpenPlaylist(playlist) },
                            ) {
                                Box(Modifier.size(140.dp).clip(RoundedCornerShape(28.dp))) {
                                    if (playlist.coverUrl != null) {
                                        AsyncImage(playlist.coverUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(140.dp))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    playlist.name, color = onGlassColor(), fontSize = 14.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (feed.dailyTracks.isNotEmpty()) {
                item(key = "daily-title", contentType = "title") {
                    Text("每日推荐", color = onGlassColor(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                items(feed.dailyTracks, key = { it.stableId }, contentType = { "track" }) { track ->
                    TrackRow(track = track, onClick = { onPlay(feed.dailyTracks, feed.dailyTracks.indexOf(track)) })
                }
            }
        }
        home.error?.let { error ->
            item(key = "error", contentType = "error") {
                Text(error, color = onGlassColor().copy(alpha = 0.7f), fontSize = 14.sp)
            }
        }
    }
}
