package io.github.h1son5633.melo.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.h1son5633.melo.data.model.PlaylistSummary
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.player.PlayerController
import io.github.h1son5633.melo.ui.auth.AuthSheetContent
import io.github.h1son5633.melo.ui.auth.WebSignInActivity
import io.github.h1son5633.melo.ui.components.BottomNavigationCapsule
import io.github.h1son5633.melo.ui.components.MiniPlayer
import io.github.h1son5633.melo.ui.components.NavTab
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassEnvironment
import io.github.h1son5633.melo.ui.glass.GlassIconButton
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.LocalGlass
import io.github.h1son5633.melo.ui.glass.MeloBackgroundArt
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor
import io.github.h1son5633.melo.ui.browse.BrowseScreen
import io.github.h1son5633.melo.ui.home.HomeScreen
import io.github.h1son5633.melo.ui.library.LibraryScreen
import io.github.h1son5633.melo.ui.player.NowPlayingScreen
import io.github.h1son5633.melo.ui.search.SearchScreen
import io.github.h1son5633.melo.ui.settings.SettingsScreen
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MeloApp(viewModel: MainViewModel, player: PlayerController) {
    val settings by viewModel.settings.collectAsState()
    val playerState by player.state.collectAsState()
    val account by viewModel.account.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val dark = when (settings.themeMode) {
        1 -> false
        2 -> true
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }

    // 双采样层（松果兄弟原则）：背景渐变层供页内卡片采样；
    // 背景+页面层供底栏/迷你播放器/弹层采样。玻璃永远是源的兄弟、不是后代。
    val bgBackdrop = rememberLayerBackdrop()
    val sceneBackdrop = rememberLayerBackdrop()
    val env = GlassEnvironment(
        dark = dark,
        strength = settings.glassStrength,
        reduceMotion = settings.reduceMotion,
        reduceTransparency = settings.reduceTransparency,
        backdrop = bgBackdrop,
        chromeBackdrop = sceneBackdrop,
    )

    var showSettings by remember { mutableStateOf(false) }
    var showPlayer by remember { mutableStateOf(false) }
    var showAuth by remember { mutableStateOf(false) }
    var openedPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    var capsuleCollapsed by remember { mutableStateOf(false) }

    val webLoginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val sourceId = result.data?.getStringExtra(WebSignInActivity.EXTRA_SOURCE_ID)
            if (sourceId != null) viewModel.onWebLoginFinished(sourceId)
        }
    }

    BackHandler(enabled = showAuth) { showAuth = false }
    BackHandler(enabled = showPlayer && !showAuth) { showPlayer = false }
    BackHandler(enabled = openedPlaylist != null && !showPlayer && !showAuth) { openedPlaylist = null }
    BackHandler(enabled = showSettings && openedPlaylist == null && !showPlayer && !showAuth) {
        showSettings = false
    }

    LaunchedEffect(playerState.message) {
        if (playerState.message != null) {
            delay(3500)
            player.clearMessage()
        }
    }

    // 列表下滑收起胶囊、上滑展开（不消费滚动）
    val collapseConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f) capsuleCollapsed = true
                else if (available.y > 6f) capsuleCollapsed = false
                return Offset.Zero
            }
        }
    }

    CompositionLocalProvider(LocalGlass provides env) {
        Box(Modifier.fillMaxSize()) {
            val tabs = remember {
                // Apple Music 五 tab 去掉广播：现在就听 / 浏览 / 资料库 / 搜索
                listOf(
                    NavTab("现在就听", MeloIcons.ListenNow),
                    NavTab("浏览", MeloIcons.Browse),
                    NavTab("资料库", MeloIcons.Library),
                    NavTab("搜索", MeloIcons.Search),
                )
            }
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })

            fun animateToPage(index: Int) {
                scope.launch {
                    pagerState.animateScrollToPage(
                        index,
                        animationSpec = if (env.reduceMotion) {
                            tween(1)
                        } else {
                            spring(dampingRatio = 0.84f, stiffness = 420f)
                        },
                    )
                }
            }

            // 场景层：背景 + 页面，被浮层玻璃采样
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(sceneBackdrop)
                    .nestedScroll(collapseConnection),
            ) {
                Box(Modifier.fillMaxSize().layerBackdrop(bgBackdrop)) {
                    MeloBackgroundArt()
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    when (page) {
                        0 -> HomeScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onOpenPlaylist = { playlist ->
                                viewModel.openPlaylist(playlist)
                                openedPlaylist = playlist
                            },
                            onAccountClick = { showAuth = true },
                            onSettingsClick = { showSettings = true },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                        1 -> BrowseScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onOpenPlaylist = { playlist ->
                                viewModel.openPlaylist(playlist)
                                openedPlaylist = playlist
                            },
                            onSettingsClick = { showSettings = true },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                        2 -> LibraryScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onSettingsClick = { showSettings = true },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                        else -> SearchScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onOpenPlaylist = { playlist ->
                                viewModel.openPlaylist(playlist)
                                openedPlaylist = playlist
                            },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                    }
                }

                // 设置页：从页面内齿轮进入，淡入 + 位移展开
                AnimatedVisibility(
                    visible = showSettings,
                    enter = fadeIn(tween(240)) + scaleIn(
                        spring(dampingRatio = 0.86f, stiffness = 320f),
                        initialScale = 0.94f,
                    ) + slideInVertically(tween(300)) { it / 10 },
                    exit = fadeOut(tween(200)) + scaleOut(tween(240), targetScale = 0.96f),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        MeloBackgroundArt()
                        Column(Modifier.fillMaxSize()) {
                            Row(
                                Modifier.fillMaxWidth().statusBarsPadding()
                                    .padding(start = 20.dp, top = 14.dp),
                            ) {
                                GlassIconButton(
                                    MeloIcons.ChevronDown, "返回",
                                    onClick = { showSettings = false }, size = 42.dp,
                                )
                            }
                            SettingsScreen(
                                viewModel = viewModel,
                                onLoginClick = { showAuth = true },
                                onSleepTimer = { minutes -> player.setSleepTimer(minutes) },
                                onQualityChange = { quality -> player.setQuality(quality) },
                            )
                        }
                    }
                }

                // 歌单页
                AnimatedVisibility(
                    visible = openedPlaylist != null,
                    enter = fadeIn(tween(240)) + slideInVertically(
                        spring(dampingRatio = 0.88f, stiffness = 340f),
                    ) { it / 8 },
                    exit = fadeOut(tween(200)) + slideOutVertically(tween(260)) { it / 10 },
                ) {
                    val playlist = openedPlaylist
                    if (playlist != null) {
                        Box(Modifier.fillMaxSize()) {
                            MeloBackgroundArt()
                            PlaylistScreen(
                                viewModel = viewModel,
                                playlist = playlist,
                                onBack = { openedPlaylist = null },
                                onPlay = { tracks, index -> player.playQueue(tracks, index) },
                                currentStableId = playerState.current?.stableId,
                                isPlaying = playerState.isPlaying,
                            )
                        }
                    }
                }
            }

            // 浮层：迷你播放器 + 胶囊（采样场景层）
            AnimatedVisibility(
                visible = !showPlayer,
                enter = slideInVertically(
                    spring(dampingRatio = 0.86f, stiffness = 320f),
                ) { it } + fadeIn(tween(240)),
                exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MiniPlayer(
                        track = playerState.current,
                        isPlaying = playerState.isPlaying,
                        progress = if (playerState.durationMs > 0) {
                            playerState.positionMs.toFloat() / playerState.durationMs
                        } else {
                            0f
                        },
                        onTogglePlay = { player.togglePlay() },
                        onNext = { player.next() },
                        onPrevious = { player.previous() },
                        onOpen = { showPlayer = true },
                    )
                    BottomNavigationCapsule(
                        tabs = tabs,
                        position = {
                            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                .coerceIn(0f, tabs.lastIndex.toFloat())
                        },
                        settledIndex = pagerState.currentPage,
                        onSelect = { index ->
                            capsuleCollapsed = false
                            animateToPage(index)
                        },
                        onDragPosition = { pos ->
                            val anchor = pos.roundToInt().coerceIn(0, tabs.lastIndex)
                            val fraction = (pos - anchor).coerceIn(-0.5f, 0.5f)
                            scope.launch {
                                runCatching { pagerState.scrollToPage(anchor, fraction) }
                            }
                        },
                        avatarUrl = account?.avatarUrl,
                        onAccountClick = { showAuth = true },
                        collapsed = capsuleCollapsed,
                        onExpand = { capsuleCollapsed = false },
                    )
                }
            }

            // 播放页：上滑展开
            AnimatedVisibility(
                visible = showPlayer,
                enter = slideInVertically(
                    spring(dampingRatio = 0.88f, stiffness = 300f),
                ) { it } + fadeIn(tween(260)),
                exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(220)),
            ) {
                NowPlayingScreen(
                    viewModel = viewModel, player = player,
                    onClose = { showPlayer = false },
                )
            }

            // 消息条
            AnimatedVisibility(
                visible = playerState.message != null,
                enter = slideInVertically(
                    spring(dampingRatio = 0.8f, stiffness = 360f),
                ) { -it } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(240)) { -it } + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                GlassSurface(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 12.dp, start = 24.dp, end = 24.dp),
                    shape = CircleShape,
                    role = GlassRole.Popover,
                    onClick = { player.clearMessage() },
                ) {
                    Text(
                        playerState.message.orEmpty(),
                        color = onGlassColor(), fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }

            // 登录弹层：scrim + 上滑
            AnimatedVisibility(
                visible = showAuth,
                enter = fadeIn(tween(260)),
                exit = fadeOut(tween(220)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable { showAuth = false },
                )
            }
            AnimatedVisibility(
                visible = showAuth,
                enter = slideInVertically(
                    spring(dampingRatio = 0.86f, stiffness = 320f),
                ) { it } + fadeIn(tween(240)),
                exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    AuthSheetContent(
                        viewModel = viewModel,
                        onWebLogin = { sourceIdForLogin ->
                            val source = viewModel.sources.first { it.id == sourceIdForLogin }
                            val domain = if (sourceIdForLogin == "netease") {
                                "https://music.163.com"
                            } else {
                                "https://www.kugou.com"
                            }
                            webLoginLauncher.launch(
                                WebSignInActivity.intent(
                                    context, source.webLoginUrl ?: domain, sourceIdForLogin, domain,
                                ),
                            )
                        },
                        onClose = { showAuth = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistScreen(
    viewModel: MainViewModel,
    playlist: PlaylistSummary,
    onBack: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    currentStableId: String? = null,
    isPlaying: Boolean = false,
) {
    val tracks by viewModel.playlistTracks.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 196.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "back", contentType = "back") {
            GlassIconButton(
                MeloIcons.ChevronDown, "返回", onClick = onBack, size = 42.dp,
                modifier = Modifier.entrance(0, "playlist-back"),
            )
        }
        item(key = "header", contentType = "header") {
            Column(
                Modifier.fillMaxWidth().entrance(1, "playlist-header"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(196.dp).clip(RoundedCornerShape(28.dp))
                        .background(onGlassColor().copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (playlist.coverUrl != null) {
                        AsyncImage(
                            playlist.coverUrl, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(196.dp),
                        )
                    } else {
                        Icon(MeloIcons.Library, null, tint = secondaryGlassColor(), modifier = Modifier.size(56.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    playlist.name, color = onGlassColor(), fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOf(
                        playlist.creator.takeIf { it.isNotBlank() },
                        if (playlist.trackCount > 0) "${playlist.trackCount} 首" else null,
                        if (tracks.isNotEmpty()) "已加载 ${tracks.size} 首" else null,
                    ).filterNotNull().joinToString(" · "),
                    color = secondaryGlassColor(), fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassSurface(
                        shape = CircleShape, role = GlassRole.Card, fillAlpha = 1.35f,
                        onClick = { if (tracks.isNotEmpty()) onPlay(tracks, 0) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(MeloIcons.Play, null, tint = onGlassColor(), modifier = Modifier.size(17.dp))
                            Text(
                                "播放全部", color = onGlassColor(), fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    GlassSurface(
                        shape = CircleShape, role = GlassRole.Card,
                        onClick = { if (tracks.isNotEmpty()) onPlay(tracks.shuffled(), 0) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(MeloIcons.Shuffle, null, tint = onGlassColor(), modifier = Modifier.size(17.dp))
                            Text(
                                "随机播放", color = onGlassColor(), fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        if (tracks.isEmpty()) {
            item(key = "loading", contentType = "loading") {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth().entrance(2, "playlist-loading"),
                    role = GlassRole.Card,
                ) {
                    Text(
                        "正在加载歌单…",
                        color = secondaryGlassColor(), fontSize = 14.sp,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }
        itemsIndexed(
            tracks,
            key = { _, track -> track.stableId },
            contentType = { _, _ -> "track" },
        ) { index, track ->
            TrackRow(
                track = track,
                isCurrent = track.stableId == currentStableId,
                isPlaying = isPlaying,
                modifier = Modifier.entrance(index, "playlist-${track.stableId}"),
                onClick = { onPlay(tracks, index) },
            )
        }
    }
}
