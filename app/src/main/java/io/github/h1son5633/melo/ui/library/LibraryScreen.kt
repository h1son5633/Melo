package io.github.h1son5633.melo.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.playlist.playlistMorphSource
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.FloatingSettingsGear
import io.github.h1son5633.melo.ui.glass.GlassDialog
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
    onOpenPlaylist: (PlaylistSummary) -> Unit = {},
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val favorites by viewModel.favorites.collectAsState()
    val history by viewModel.history.collectAsState()
    val local by viewModel.localTracks.collectAsState()
    val localLoaded by viewModel.localLoaded.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val audioPermission = if (android.os.Build.VERSION.SDK_INT >= 33) {
        android.Manifest.permission.READ_MEDIA_AUDIO
    } else {
        android.Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) viewModel.loadLocalTracks() }
    fun requestLocalMusic() {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context, audioPermission,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.loadLocalTracks() else permissionLauncher.launch(audioPermission)
    }
    val savedPlaylists by viewModel.savedPlaylists.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val tracks = when (tab) { 0 -> favorites; 1 -> history; 2 -> local; else -> emptyList() }
    val counts = listOf(favorites.size, history.size, local.size, savedPlaylists.size)

    // 浮层布局：内容全屏在下录制为 contentBackdrop，标题/页签/计数行
    // 悬浮其上采该层真玻璃，内容滚动从玻璃下透出，不实色覆盖。
    val contentBackdrop = rememberLayerBackdrop()
    val headerTop = statusBarTopPadding() + 18.dp
    Box(modifier = modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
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
            val currentTracks = when (currentTab) {
                0 -> favorites; 1 -> history; 2 -> local; else -> emptyList()
            }
            if (currentTab == 3 && savedPlaylists.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = headerTop + 175.dp, bottom = 196.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        savedPlaylists,
                        key = { _, pl -> pl.sourceId + ":" + pl.remoteId },
                        contentType = { _, _ -> "playlist" },
                    ) { index, pl ->
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth()
                                .entrance(index, "lib-pl-" + pl.remoteId),
                            role = GlassRole.Card,
                            onClick = { onOpenPlaylist(pl) },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(52.dp).playlistMorphSource(pl, 10f).background(
                                        onGlassColor().copy(alpha = 0.08f),
                                        RoundedCornerShape(10.dp),
                                    ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        MeloIcons.Music, null,
                                        tint = secondaryGlassColor(),
                                        modifier = Modifier.size(22.dp),
                                    )
                                    if (pl.coverUrl != null) {
                                        coil3.compose.AsyncImage(
                                            pl.coverUrl, null,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier.size(52.dp),
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        pl.name, color = onGlassColor(), fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium, maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        listOf(pl.creator, if (pl.trackCount > 0) pl.trackCount.toString() + " 首" else "")
                                            .filter { it.isNotBlank() }.joinToString(" · "),
                                        color = secondaryGlassColor(), fontSize = 13.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (currentTracks.isEmpty() && currentTab != 3 || currentTab == 3 && savedPlaylists.isEmpty()) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = headerTop + 199.dp),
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
                                3 -> MeloIcons.Library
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
                                3 -> "还没有收藏的歌单"
                                else -> if (localLoaded) "没有扫描到本地音乐" else "本地音乐未加载"
                            },
                            color = onGlassColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when (currentTab) {
                                0 -> "在播放页点爱心，就会收进这里"
                                1 -> "听过的歌会出现在这里"
                                3 -> "在歌单页点 +，歌单本身会收进这里"
                                else -> if (localLoaded) {
                                "设备里暂无符合条件的音乐文件（通话录音已过滤）"
                            } else {
                                "点下方按钮才会请求音频权限并扫描，通话录音不会显示。已授权可在系统设置里随时撤销。"
                            }
                            },
                            color = secondaryGlassColor(), fontSize = 13.sp,
                        )
                        if (currentTab == 2 && !localLoaded) {
                            GlassSurface(
                                role = GlassRole.Card,
                                onClick = { requestLocalMusic() },
                            ) {
                                Text(
                                    "加载本地音乐", color = onGlassColor(), fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = headerTop + 175.dp, bottom = 196.dp),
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
    Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .padding(horizontal = 16.dp).padding(top = headerTop),
        ) {
        Row(
            Modifier.fillMaxWidth().padding(end = 64.dp, bottom = 14.dp).entrance(0, "library-header"),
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
        }
        GlassSegmented(
            options = listOf("我喜欢", "最近播放", "本地音乐", "收藏歌单"),
            selectedIndex = tab,
            onSelect = { tab = it },
            backdropOverride = contentBackdrop,
            modifier = Modifier.fillMaxWidth().entrance(1, "library-segmented"),
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().entrance(2, "library-count"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (tab == 3) "${counts[tab]} 张歌单" else "${counts[tab]} 首歌曲",
                color = secondaryGlassColor(), fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            if (tab == 0 && favorites.isNotEmpty()) {
                GlassSurface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    role = GlassRole.Card,
                    backdropOverride = contentBackdrop,
                    onClick = { confirmClear = true },
                ) {
                    Text(
                        "清空喜欢", color = onGlassColor(), fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.size(8.dp))
            }
            if (tracks.isNotEmpty()) {
                GlassSurface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    role = GlassRole.Card,
                    backdropOverride = contentBackdrop,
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

        }
        if (onSettingsClick != null) {
            FloatingSettingsGear(
                onClick = onSettingsClick,
                modifier = Modifier.align(Alignment.TopEnd),
                backdropOverride = contentBackdrop,
            )
        }
    }
    if (confirmClear) {
        GlassDialog(onDismiss = { confirmClear = false }) {
            Column(
                Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "清空全部喜欢？", color = onGlassColor(), fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "将删除本地「我喜欢」里的 ${favorites.size} 首歌曲，此操作不可恢复。",
                    color = secondaryGlassColor(), fontSize = 14.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSurface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        role = GlassRole.Card,
                        onClick = { confirmClear = false },
                    ) {
                        Text(
                            "取消", color = onGlassColor(), fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 11.dp),
                        )
                    }
                    GlassSurface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        role = GlassRole.Card,
                        onClick = {
                            confirmClear = false
                            viewModel.clearFavorites()
                        },
                    ) {
                        Text(
                            "清空", color = androidx.compose.ui.graphics.Color(0xFFFF453A),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }
    }
}
