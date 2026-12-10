package io.github.h1son5633.melo.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.h1son5633.melo.player.PlayMode
import io.github.h1son5633.melo.player.PlayerController
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassIconButton
import io.github.h1son5633.melo.ui.glass.GlassSlider
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.formatDuration
import io.github.h1son5633.melo.ui.glass.onGlassColor

@Composable
fun NowPlayingScreen(
    viewModel: MainViewModel,
    player: PlayerController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by player.state.collectAsState()
    val track = state.current
    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var isFavorite by remember(track?.stableId) { mutableStateOf(false) }

    LaunchedEffect(track?.stableId) {
        if (track != null) {
            viewModel.loadLyrics(track)
            isFavorite = viewModel.isFavorite(track)
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        GlassIconButton(MeloIcons.ChevronDown, "关闭", onClick = onClose, size = 40.dp)
        Spacer(Modifier.height(20.dp))

        if (track == null) {
            Text("还没有在播的歌", color = onGlassColor(), fontSize = 18.sp)
            return@Column
        }

        if (showQueue) {
            Text("播放队列", color = onGlassColor(), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(state.queue, key = { _, item -> item.stableId }, contentType = { _, _ -> "track" }) { index, item ->
                    TrackRow(
                        track = item,
                        onClick = { player.playQueue(state.queue, index) },
                        onMore = { player.removeQueueItem(index) },
                    )
                }
            }
        } else if (showLyrics) {
            LyricsView(viewModel = viewModel, positionMs = state.positionMs, onSeek = { player.seekTo(it) })
        } else {
            val coverScale by animateFloatAsState(
                targetValue = if (state.isPlaying) 1f else 0.88f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 200f),
                label = "cover-scale",
            )
            Box(
                modifier = Modifier.fillMaxWidth().scale(coverScale).clip(RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (track.artworkUrl != null) {
                    AsyncImage(
                        track.artworkUrl, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                    )
                } else {
                    Icon(MeloIcons.Music, null, tint = onGlassColor(), modifier = Modifier.size(80.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = onGlassColor(), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artists, color = onGlassColor().copy(alpha = 0.65f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                GlassIconButton(
                    icon = if (isFavorite) MeloIcons.HeartFilled else MeloIcons.Heart,
                    contentDescription = "喜欢",
                    onClick = { viewModel.toggleFavorite(track); isFavorite = !isFavorite },
                )
            }
            Spacer(Modifier.height(16.dp))
            GlassSlider(
                value = state.positionMs.toFloat(),
                onValueChange = { player.seekTo(it.toLong()) },
                valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatDuration(state.positionMs), color = onGlassColor().copy(alpha = 0.7f), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.weight(1f))
                Text(formatDuration(state.durationMs), color = onGlassColor().copy(alpha = 0.7f), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(MeloIcons.Previous, "上一首", onClick = { player.previous() }, size = 56.dp, iconSize = 26.dp)
                GlassIconButton(
                    if (state.isPlaying) MeloIcons.Pause else MeloIcons.Play,
                    if (state.isPlaying) "暂停" else "播放",
                    onClick = { player.togglePlay() }, size = 72.dp, iconSize = 32.dp,
                )
                GlassIconButton(MeloIcons.Next, "下一首", onClick = { player.next() }, size = 56.dp, iconSize = 26.dp)
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            GlassIconButton(MeloIcons.Lyrics, "歌词", onClick = { showLyrics = !showLyrics; showQueue = false })
            GlassIconButton(MeloIcons.Quality, "音质", onClick = {
                val next = when (state.quality) { "standard" -> "high"; "high" -> "lossless"; else -> "standard" }
                player.setQuality(next)
                viewModel.updateSettings { it.copy(quality = next) }
            })
            GlassIconButton(MeloIcons.List, "队列", onClick = { showQueue = !showQueue; showLyrics = false })
            GlassIconButton(
                when (state.mode) {
                    PlayMode.SHUFFLE -> MeloIcons.Shuffle
                    PlayMode.REPEAT_ONE -> MeloIcons.RepeatOne
                    PlayMode.SEQUENCE -> MeloIcons.Repeat
                },
                "播放模式",
                onClick = {
                    val next = when (state.mode) {
                        PlayMode.SEQUENCE -> PlayMode.SHUFFLE
                        PlayMode.SHUFFLE -> PlayMode.REPEAT_ONE
                        PlayMode.REPEAT_ONE -> PlayMode.SEQUENCE
                    }
                    player.setMode(next)
                },
            )
        }
    }
}

@Composable
private fun LyricsView(viewModel: MainViewModel, positionMs: Long, onSeek: (Long) -> Unit) {
    val lyrics by viewModel.lyrics.collectAsState()
    val listState = rememberLazyListState()
    val lines = lyrics?.lines.orEmpty()
    val currentIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    LaunchedEffect(currentIndex) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(currentIndex.coerceIn(0, lines.lastIndex))
    }
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("暂无歌词", color = onGlassColor().copy(alpha = 0.6f), fontSize = 16.sp)
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().height(420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines, key = { index, _ -> index }, contentType = { _, _ -> "lyric" }) { index, line ->
            val active = index == currentIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().clickable { onSeek(line.timeMs) },
            ) {
                Text(
                    line.text,
                    color = if (active) onGlassColor() else onGlassColor().copy(alpha = 0.45f),
                    fontSize = if (active) 20.sp else 16.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                )
                line.translation?.let {
                    Text(it, color = onGlassColor().copy(alpha = 0.5f), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
