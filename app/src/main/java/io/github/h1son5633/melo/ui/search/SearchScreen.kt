package io.github.h1son5633.melo.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassChip
import io.github.h1son5633.melo.ui.glass.GlassIconButton
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSearchField
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.statusBarTopPadding
import io.github.h1son5633.melo.ui.playlist.playlistMorphSource
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val search by viewModel.search.collectAsState()
    // 不自动抢焦点：点搜索框才弹键盘；切后台清焦点，回前台不重弹 IME
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) focusManager.clearFocus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 浮层布局：结果列表全屏在下并录制为 resultsBackdrop，搜索框与
    // 歌曲/歌手选择器悬浮其上采该层真玻璃，结果滚动时从玻璃下透出，
    // 不是实色覆盖。采样源是浮层的兄弟子树，不自采样成环。
    val resultsBackdrop = rememberLayerBackdrop()
    val headerTop = statusBarTopPadding() + 18.dp
    val showHistory = search.tracks.isEmpty() && search.playlists.isEmpty() &&
        search.history.isNotEmpty() && !search.loading
    val showEmpty = !search.loading && search.query.isNotBlank() &&
        search.tracks.isEmpty() && search.playlists.isEmpty()
    Box(modifier = modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(resultsBackdrop)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = headerTop + 175.dp, bottom = 196.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (search.loading) {
                item(key = "loading", contentType = "loading") { SearchLoading() }
            }
            if (showHistory) {
                item(key = "history", contentType = "history") {
                    Column {
                        Text(
                            "搜索历史", color = onGlassColor(), fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            search.history.forEachIndexed { index, item ->
                                GlassChip(
                                    text = item,
                                    selected = false,
                                    onClick = {
                                        viewModel.updateSearchQuery(item)
                                        viewModel.performSearch()
                                    },
                                    modifier = Modifier.entrance(index, "history-$item"),
                                )
                            }
                        }
                    }
                }
            }
            if (showEmpty) {
                item(key = "empty", contentType = "empty") {
                    GlassSurface(modifier = Modifier.fillMaxWidth(), role = GlassRole.Card) {
                        Column(
                            Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                MeloIcons.Search, null,
                                tint = secondaryGlassColor(), modifier = Modifier.size(34.dp),
                            )
                            Text(search.error ?: "没有找到结果", color = onGlassColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("换个关键词，或切换音源再试试", color = secondaryGlassColor(), fontSize = 13.sp)
                        }
                    }
                }
            }
            if (search.typeIndex == 3) {
                itemsIndexed(
                    search.playlists,
                    key = { _, playlist -> playlist.remoteId },
                    contentType = { _, _ -> "playlist" },
                ) { index, playlist ->
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth()
                            .entrance(index, "search-pl-${playlist.remoteId}"),
                        shape = RoundedCornerShape(22.dp),
                        role = GlassRole.Card,
                        fillAlpha = 0.72f,
                        pressScale = 0.018f,
                        onClick = { onOpenPlaylist(playlist) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(56.dp).playlistMorphSource(playlist, 14f).clip(RoundedCornerShape(14.dp))
                                    .background(onGlassColor().copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (playlist.coverUrl != null) {
                                    AsyncImage(
                                        playlist.coverUrl, null, contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(56.dp),
                                    )
                                } else {
                                    Icon(MeloIcons.Library, null, tint = secondaryGlassColor(), modifier = Modifier.size(24.dp))
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    playlist.name, color = onGlassColor(), fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    listOf(
                                        if (playlist.trackCount > 0) "${playlist.trackCount} 首" else null,
                                        playlist.creator.takeIf { it.isNotBlank() },
                                    ).filterNotNull().joinToString(" · "),
                                    color = secondaryGlassColor(), fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    search.tracks,
                    key = { _, track -> track.stableId },
                    contentType = { _, _ -> "track" },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.stableId == currentStableId,
                        isPlaying = isPlaying,
                        modifier = Modifier.entrance(index, "search-${track.stableId}"),
                        onClick = { onPlay(search.tracks, index) },
                    )
                }
            }
        }
        }
        // 悬浮搜索头：标题 + 搜索框 + 选择器，玻璃采结果层
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .padding(horizontal = 16.dp).padding(top = headerTop),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 14.dp).entrance(0, "search-header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onBack != null) {
                    GlassIconButton(MeloIcons.ChevronDown, "返回", onClick = onBack, size = 42.dp, backdropOverride = resultsBackdrop)
                }
                Text(
                    "搜索", color = onGlassColor(), fontSize = 34.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                )
            }
            GlassSearchField(
                value = search.query,
                onValueChange = { viewModel.updateSearchQuery(it) },
                placeholder = "搜索歌曲、专辑、歌手、歌单",
                onSearch = { viewModel.performSearch() },
                backdropOverride = resultsBackdrop,
                modifier = Modifier.fillMaxWidth().entrance(1, "search-field"),
            )
            Spacer(Modifier.height(12.dp))
            GlassSegmented(
                options = listOf("歌曲", "专辑", "歌手", "歌单"),
                selectedIndex = search.typeIndex,
                onSelect = { viewModel.updateSearchType(it) },
                backdropOverride = resultsBackdrop,
                modifier = Modifier.fillMaxWidth().entrance(2, "search-segments"),
            )
        }
    }
}

@Composable
private fun SearchLoading() {
    val transition = rememberInfiniteTransition(label = "search-loading")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "search-loading-alpha",
    )
    Column(
        Modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(4) {
            Box(
                Modifier.fillMaxWidth().height(76.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.28f)),
            )
        }
    }
}
