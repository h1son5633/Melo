package io.github.h1son5633.melo.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import io.github.h1son5633.melo.ui.glass.GlassChip
import io.github.h1son5633.melo.ui.glass.FloatingSettingsGear
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.horizontalBleed
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.statusBarTopPadding
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor
import io.github.h1son5633.melo.ui.home.SectionTitle
import io.github.h1son5633.melo.ui.playlist.playlistMorphSource

/**
 * 浏览（Apple Music 四 tab 之一）：用现有音源首页数据撑起——
 * 推荐歌单网格、每日推荐曲目、按歌单名关键词的分类筛选，全部真实数据。
 */
@Composable
fun BrowseScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    modifier: Modifier = Modifier,
    onSettingsClick: (() -> Unit)? = null,
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val home by viewModel.home.collectAsState()
    val sources = viewModel.sources
    val sourceId by viewModel.sourceId.collectAsState()
    var category by remember { mutableStateOf(0) }
    val categories = listOf("全部", "华语", "流行", "摇滚", "电子", "民谣", "说唱", "轻音乐")
    val feed = home.feed
    val playlists = feed?.playlists.orEmpty()
    val filtered = if (category == 0) {
        playlists
    } else {
        playlists.filter { it.name.contains(categories[category]) }
            .ifEmpty { playlists }
    }

    Box(modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusBarTopPadding() + 18.dp, bottom = 196.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header", contentType = "header") {
            Row(
                Modifier.fillMaxWidth().padding(end = 64.dp).entrance(0, "browse-header"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "发现新音乐", color = secondaryGlassColor(), fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "发现", color = onGlassColor(), fontSize = 34.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                    )
                }
            }
        }
        item(key = "categories", contentType = "chips") {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.entrance(2, "browse-categories").horizontalBleed(),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                itemsIndexed(categories, key = { _, name -> name }) { index, name ->
                    GlassChip(
                        text = name,
                        selected = category == index,
                        onClick = { category = index },
                    )
                }
            }
        }

        if (home.needsLogin) {
            item(key = "needs-login", contentType = "placeholder") {
                GlassSurface(modifier = Modifier.fillMaxWidth(), role = GlassRole.Card) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("热门歌单", color = onGlassColor(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("登录后显示", color = secondaryGlassColor(), fontSize = 14.sp)
                        Text("为你推荐", color = onGlassColor(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("登录后显示 · 搜索仍可使用", color = secondaryGlassColor(), fontSize = 14.sp)
                    }
                }
            }
        }
        if (home.loading && feed == null) {
            item(key = "loading", contentType = "loading") {
                GlassSurface(modifier = Modifier.fillMaxWidth(), role = GlassRole.Card) {
                    Text(
                        "正在加载推荐…", color = secondaryGlassColor(), fontSize = 14.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        if (filtered.isNotEmpty()) {
            item(key = "playlists-title", contentType = "title") {
                SectionTitle("热门歌单", "来自${sources.firstOrNull { it.id == sourceId }?.displayName ?: "当前音源"}")
            }
            itemsIndexed(
                filtered.chunked(2),
                key = { _, row -> row.joinToString("-") { it.remoteId } },
                contentType = { _, _ -> "playlist-row" },
            ) { rowIndex, row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEachIndexed { colIndex, playlist ->
                        BrowsePlaylistCard(
                            playlist = playlist,
                            modifier = Modifier.weight(1f)
                                .entrance(rowIndex * 2 + colIndex, "browse-${playlist.remoteId}"),
                            onClick = { onOpenPlaylist(playlist) },
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        val daily = feed?.dailyTracks.orEmpty()
        if (daily.isNotEmpty()) {
            item(key = "daily-title", contentType = "title") {
                SectionTitle("为你推荐", "每日更新")
            }
            itemsIndexed(
                daily.take(15),
                key = { _, track -> "browse-${track.stableId}" },
                contentType = { _, _ -> "track" },
            ) { index, track ->
                TrackRow(
                    track = track,
                    isCurrent = track.stableId == currentStableId,
                    isPlaying = isPlaying,
                    modifier = Modifier.entrance(index, "browse-track-${track.stableId}"),
                    onClick = { onPlay(daily, index) },
                )
            }
        }

        home.error?.let { error ->
            item(key = "error", contentType = "error") {
                GlassSurface(modifier = Modifier.fillMaxWidth(), role = GlassRole.Card) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("加载失败", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(error, color = secondaryGlassColor(), fontSize = 14.sp)
                        GlassSurface(shape = CircleShape, role = GlassRole.Card, onClick = { viewModel.loadHome() }) {
                            Text(
                                "重试", color = onGlassColor(), fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
        if (onSettingsClick != null) {
            FloatingSettingsGear(onClick = onSettingsClick, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun BrowsePlaylistCard(
    playlist: PlaylistSummary,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).playlistMorphSource(playlist)
                .clip(RoundedCornerShape(24.dp))
                .background(onGlassColor().copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            if (playlist.coverUrl != null) {
                AsyncImage(
                    playlist.coverUrl, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(MeloIcons.Library, null, tint = secondaryGlassColor(), modifier = Modifier.size(44.dp))
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)),
                        startY = 320f,
                    ),
                ),
            )
            if (playlist.trackCount > 0) {
                GlassSurface(
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                    shape = CircleShape,
                    role = GlassRole.Card,
                    fillAlpha = 0.9f,
                ) {
                    Text(
                        "${playlist.trackCount} 首", color = onGlassColor(), fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.name, color = onGlassColor(), fontSize = 14.sp,
            fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (playlist.creator.isNotBlank()) {
            Text(
                playlist.creator, color = secondaryGlassColor(), fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
