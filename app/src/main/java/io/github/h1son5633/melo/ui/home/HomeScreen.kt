package io.github.h1son5633.melo.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassCircleButton
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSampling
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.horizontalBleed
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.statusBarTopPadding
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onAccountClick: () -> Unit,
    onSettingsClick: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val home by viewModel.home.collectAsState()
    val account by viewModel.account.collectAsState()
    val history by viewModel.history.collectAsState()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusBarTopPadding() + 18.dp, bottom = 196.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header", contentType = "header") {
            Row(
                Modifier.fillMaxWidth().entrance(0, "home-header"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        account?.displayName?.let { "Melo · 你好，$it" } ?: "Melo",
                        color = secondaryGlassColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "主页", color = onGlassColor(), fontSize = 34.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                    )
                }
                if (onSettingsClick != null) {
                    GlassCircleButton(size = 48.dp, onClick = onSettingsClick) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(MeloIcons.Settings, "设置", tint = onGlassColor(), modifier = Modifier.size(23.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                GlassCircleButton(size = 48.dp, onClick = onAccountClick) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (account?.avatarUrl != null) {
                            AsyncImage(
                                account!!.avatarUrl, null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(48.dp).clip(CircleShape),
                            )
                        } else {
                            Icon(MeloIcons.User, null, tint = onGlassColor(), modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
        if (onSearchClick != null) {
            item(key = "search-bar", contentType = "search") {
                // 松果 TopLevelSearchChrome 数值：行高 48dp、胶囊表面 44dp 全圆角、
                // 松果玻璃、内边距横 14dp、图标 24dp、图标文字间距 8dp、
                // 占位 16sp/行高 22sp；点按进搜索页，不自动弹键盘
                Box(
                    Modifier.fillMaxWidth().height(48.dp).entrance(1, "home-search"),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = CircleShape,
                        role = GlassRole.Shell,
                        // 页内玻璃只采背景层：搜索条在 sceneBackdrop 层内，
                        // 采场景层会自采样成环（v0.2.3 启动卡退主因）
                        sampling = GlassSampling.Page,
                        haloScale = 0.35f,
                        onClick = onSearchClick,
                    ) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                MeloIcons.Search, null, tint = secondaryGlassColor(),
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                "搜索歌曲、歌单", color = secondaryGlassColor(),
                                fontSize = 16.sp, lineHeight = 22.sp,
                            )
                        }
                    }
                }
            }
        }
        val feed = home.feed
        if (home.loading && feed == null) {
            item(key = "skeleton", contentType = "skeleton") { HomeSkeleton() }
        } else if (feed != null) {
            if (feed.dailyTracks.isNotEmpty()) {
                item(key = "daily-title", contentType = "title") {
                    SectionTitle("每日推荐", "为你精选的今日歌曲")
                }
                item(key = "daily", contentType = "daily") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.horizontalBleed(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        itemsIndexed(
                            feed.dailyTracks.take(12),
                            key = { _, track -> track.stableId },
                            contentType = { _, _ -> "daily-card" },
                        ) { index, track ->
                            DailyCard(
                                track = track,
                                isCurrent = track.stableId == currentStableId,
                                modifier = Modifier.entrance(index, "daily-${track.stableId}"),
                                onClick = { onPlay(feed.dailyTracks, index) },
                            )
                        }
                    }
                }
            }
            if (feed.playlists.isNotEmpty()) {
                item(key = "playlists-title", contentType = "title") {
                    SectionTitle("推荐歌单", "来自当前音源")
                }
                item(key = "playlists", contentType = "playlists") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.horizontalBleed(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        itemsIndexed(
                            feed.playlists,
                            key = { _, playlist -> playlist.remoteId },
                            contentType = { _, _ -> "playlist" },
                        ) { index, playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                modifier = Modifier.entrance(index, "pl-${playlist.remoteId}"),
                                onClick = { onOpenPlaylist(playlist) },
                            )
                        }
                    }
                }
            }
            if (feed.dailyTracks.size > 12) {
                item(key = "more-title", contentType = "title") {
                    SectionTitle("继续听", null)
                }
                itemsIndexed(
                    feed.dailyTracks.drop(12),
                    key = { _, track -> track.stableId },
                    contentType = { _, _ -> "track" },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.stableId == currentStableId,
                        isPlaying = isPlaying,
                        modifier = Modifier.entrance(index, "more-${track.stableId}"),
                        onClick = { onPlay(feed.dailyTracks, index + 12) },
                    )
                }
            }
        }

        if (history.isNotEmpty()) {
            item(key = "recent-title", contentType = "title") {
                SectionTitle("最近播放", null)
            }
            itemsIndexed(
                history.take(5),
                key = { _, track -> "recent-${track.stableId}" },
                contentType = { _, _ -> "track" },
            ) { index, track ->
                TrackRow(
                    track = track,
                    isCurrent = track.stableId == currentStableId,
                    isPlaying = isPlaying,
                    modifier = Modifier.entrance(index, "recent-${track.stableId}"),
                    onClick = { onPlay(history, index) },
                )
            }
        }

        home.error?.let { error ->
            item(key = "error", contentType = "error") {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth().entrance(0, "home-error"),
                    role = GlassRole.Card,
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("加载失败", color = onGlassColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(error, color = secondaryGlassColor(), fontSize = 14.sp)
                        GlassSurface(shape = CircleShape, onClick = { viewModel.loadHome() }) {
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
        item(key = "tail", contentType = "tail") { Spacer(Modifier.height(2.dp)) }
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String?) {
    Column(Modifier.entrance(0, "title-$title")) {
        Text(
            title, color = onGlassColor(), fontSize = 22.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp,
        )
        if (subtitle != null) {
            Text(subtitle, color = secondaryGlassColor(), fontSize = 13.sp)
        }
    }
}

@Composable
private fun DailyCard(
    track: Track,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(track.artworkUrl) {
        track.artworkUrl?.let { ImageRequest.Builder(context).data(it).crossfade(320).build() }
    }
    GlassSurface(
        modifier = modifier.width(224.dp),
        shape = RoundedCornerShape(28.dp),
        role = GlassRole.Card,
        fillAlpha = if (isCurrent) 1.3f else 0.9f,
        pressScale = 0.025f,
        onClick = onClick,
    ) {
        Column(Modifier.padding(10.dp)) {
            Box(
                Modifier.size(204.dp).clip(RoundedCornerShape(20.dp))
                    .background(onGlassColor().copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                if (request != null) {
                    AsyncImage(request, null, contentScale = ContentScale.Crop, modifier = Modifier.size(204.dp))
                } else {
                    Icon(MeloIcons.Music, null, tint = onGlassColor().copy(alpha = 0.55f), modifier = Modifier.size(56.dp))
                }
                Box(
                    Modifier.size(204.dp).background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)),
                            startY = 420f,
                        ),
                    ),
                )
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(12.dp)
                        .size(40.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(MeloIcons.Play, null, tint = Color(0xFF1D2033), modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                track.title, color = onGlassColor(), fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                track.artists, color = secondaryGlassColor(), fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: PlaylistSummary,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(playlist.coverUrl) {
        playlist.coverUrl?.let { ImageRequest.Builder(context).data(it).crossfade(320).build() }
    }
    Column(modifier = modifier.width(156.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.size(156.dp).clip(RoundedCornerShape(24.dp))
                .background(onGlassColor().copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            if (request != null) {
                AsyncImage(request, null, contentScale = ContentScale.Crop, modifier = Modifier.size(156.dp))
            } else {
                Icon(MeloIcons.Library, null, tint = onGlassColor().copy(alpha = 0.55f), modifier = Modifier.size(44.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.name, color = onGlassColor(), fontSize = 14.sp,
            fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (playlist.trackCount > 0) {
            Text("${playlist.trackCount} 首", color = secondaryGlassColor(), fontSize = 12.sp)
        }
    }
}

@Composable
private fun HomeSkeleton() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeleton-alpha",
    )
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(2) {
                Box(
                    Modifier.width(228.dp).height(288.dp)
                        .graphicsLayer { this.alpha = alpha }
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                )
            }
        }
        repeat(3) {
            Box(
                Modifier.fillMaxWidth().height(76.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.28f)),
            )
        }
    }
}
