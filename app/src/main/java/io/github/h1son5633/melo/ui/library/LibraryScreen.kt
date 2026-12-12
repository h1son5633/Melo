package io.github.h1son5633.melo.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSegmented
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.statusBarTopPadding
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor

@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onPlay: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
    onSettingsClick: (() -> Unit)? = null,
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.history.collectAsState()
    val local by viewModel.localTracks.collectAsState()
    var tab by remember { mutableStateOf(0) }
    val tracks = when (tab) { 0 -> favorites; 1 -> history; else -> local }
    val counts = listOf(favorites.size, history.size, local.size)

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = statusBarTopPadding())) {
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 14.dp).entrance(0, "library-header"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "你的收藏", color = secondaryGlassColor(), fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "资料库", color = onGlassColor(), fontSize = 34.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                )
            }
            if (onSettingsClick != null) {
                io.github.h1son5633.melo.ui.glass.GlassIconButton(
                    MeloIcons.Settings, "设置", onClick = onSettingsClick, size = 46.dp,
                )
            }
        }
        GlassSegmented(
            options = listOf("我喜欢", "最近播放", "本地音乐"),
            selectedIndex = tab,
            onSelect = { tab = it; if (it == 2) viewModel.loadLocalTracks() },
            modifier = Modifier.fillMaxWidth().entrance(1, "library-segmented"),
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().entrance(2, "library-count"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${counts[tab]} 首歌曲",
                color = secondaryGlassColor(), fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            if (tracks.isNotEmpty()) {
                GlassSurface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    role = GlassRole.Card,
                    onClick = { onPlay(tracks.shuffled(), 0) },
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(MeloIcons.Shuffle, null, tint = onGlassColor(), modifier = Modifier.size(16.dp))
                        Text(
                            "随机播放", color = onGlassColor(), fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(240)) + slideInHorizontally(tween(300)) { width ->
                    if (targetState > initialState) width / 6 else -width / 6
                }).togetherWith(fadeOut(tween(160)))
            },
            label = "library-tab",
            modifier = Modifier.fillMaxSize(),
        ) { currentTab ->
            val currentTracks = when (currentTab) { 0 -> favorites; 1 -> history; else -> local }
            if (currentTracks.isEmpty()) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    role = GlassRole.Card,
                ) {
                    Column(
                        Modifier.padding(20.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            when (currentTab) {
                                0 -> MeloIcons.Heart
                                1 -> MeloIcons.List
                                else -> MeloIcons.Music
                            },
                            null,
                            tint = secondaryGlassColor(),
                            modifier = Modifier.size(38.dp),
                        )
                        Text(
                            when (currentTab) {
                                0 -> "还没有喜欢的歌曲"
                                1 -> "还没有播放记录"
                                else -> "没有扫描到本地音乐"
                            },
                            color = onGlassColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when (currentTab) {
                                0 -> "在播放页点爱心，就会收进这里"
                                1 -> "听过的歌会出现在这里"
                                else -> "需要音频权限，或设备里暂无音频文件"
                            },
                            color = secondaryGlassColor(), fontSize = 13.sp,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 196.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        currentTracks,
                        key = { _, track -> track.stableId },
                        contentType = { _, _ -> "track" },
                    ) { index, track ->
                        TrackRow(
                            track = track,
                            isCurrent = track.stableId == currentStableId,
                            isPlaying = isPlaying,
                            modifier = Modifier.entrance(index, "lib-$currentTab-${track.stableId}"),
                            onClick = { onPlay(currentTracks, index) },
                        )
                    }
                }
            }
        }
    }
}
