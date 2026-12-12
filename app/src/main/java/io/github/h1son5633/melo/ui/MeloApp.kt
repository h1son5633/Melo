package io.github.h1son5633.melo.ui

import android.app.Activity
import androidx.compose.ui.util.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import io.github.h1son5633.melo.ui.glass.GlassSampling
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.LocalGlass
import io.github.h1son5633.melo.ui.glass.MeloBackgroundArt
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.NoRippleIndication
import io.github.h1son5633.melo.ui.glass.entrance
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor
import io.github.h1son5633.melo.ui.browse.BrowseScreen
import io.github.h1son5633.melo.ui.home.HomeScreen
import io.github.h1son5633.melo.ui.library.LibraryScreen
import io.github.h1son5633.melo.ui.playlist.PlaylistMorphOrigin
import io.github.h1son5633.melo.ui.playlist.PlaylistScreen
import io.github.h1son5633.melo.ui.player.NowPlayingScreen
import io.github.h1son5633.melo.ui.search.SearchScreen
import io.github.h1son5633.melo.ui.settings.SettingsScreen
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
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
    var playlistTheme by remember { mutableStateOf<androidx.compose.ui.graphics.Color?>(null) }
    var showPlayer by remember { mutableStateOf(false) }
    // 松果 SongPlayerOrigin 等效：记录迷你播放器封面源位置，展开时封面飞行放大
    var miniArtworkBounds by remember { mutableStateOf<Rect?>(null) }
    var bigCoverBounds by remember { mutableStateOf<Rect?>(null) }
    // morph 起止 bounds 在触发瞬间冻结：飞行中迷你条退场/大封面实测回填
    // 都不再改源/目标，消除首帧与中途跳变
    var morphSourceBounds by remember { mutableStateOf<Rect?>(null) }
    var morphTargetBounds by remember { mutableStateOf<Rect?>(null) }
    var playerClosing by remember { mutableStateOf(false) }
    val playerMorph = remember { Animatable(0f) }
    LaunchedEffect(showPlayer) {
        if (showPlayer && !playerClosing) {
            playerMorph.snapTo(0f)
            // 等大封面实测 bounds 回填再起飞，目标不用估算、飞行中不换目标
            var waited = 0
            while (bigCoverBounds == null && waited++ < 20) delay(16)
            morphTargetBounds = bigCoverBounds
            playerMorph.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 320f))
        }
    }
    fun openPlayer() {
        morphSourceBounds = miniArtworkBounds
        morphTargetBounds = null
        bigCoverBounds = null
        showPlayer = true
    }
    // 关闭反向 morph：大封面缩回迷你封面 bounds、背景控件随 morph 淡出，
    // 不是整页下滑。下拉/返回/关闭钮都走这里。
    fun closePlayer() {
        if (!showPlayer || playerClosing) return
        morphTargetBounds = bigCoverBounds ?: morphTargetBounds
        morphSourceBounds = morphSourceBounds ?: miniArtworkBounds
        playerClosing = true
        scope.launch {
            playerMorph.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 340f))
            showPlayer = false
            playerClosing = false
        }
    }
    var openedPlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    // 歌单卡封面 morph（松果 ReferenceCardMorph 等效）
    val playlistMorph = remember { Animatable(0f) }
    var playlistClosing by remember { mutableStateOf(false) }
    fun openPlaylistUi(playlist: PlaylistSummary) {
        // 注意：这里曾误写成递归调用自身，点歌单即栈溢出卡退（v0.2.5 真因）
        PlaylistMorphOrigin.capture(playlist)
        playlistClosing = false
        openedPlaylist = playlist
        viewModel.openPlaylist(playlist)
    }
    fun closePlaylist() {
        if (playlistClosing) return
        playlistClosing = true
        scope.launch {
            playlistMorph.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 340f))
            openedPlaylist = null
            playlistClosing = false
        }
    }
    LaunchedEffect(openedPlaylist) {
        if (openedPlaylist != null && !playlistClosing) {
            playlistMorph.snapTo(0f)
            playlistMorph.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 340f))
        }
    }
    var showAuth by rememberSaveable { mutableStateOf(false) }

    val webLoginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val sourceId = result.data?.getStringExtra(WebSignInActivity.EXTRA_SOURCE_ID)
            if (sourceId != null) viewModel.onWebLoginFinished(sourceId)
        }
    }

    // 状态栏明暗跟随歌单主题（FloatingElements systemBarAppearance 等效）
    val view = androidx.compose.ui.platform.LocalView.current
    val themeLuminance = playlistTheme?.let {
        0.2126f * it.red + 0.7152f * it.green + 0.0722f * it.blue
    }
    androidx.compose.runtime.LaunchedEffect(openedPlaylist, themeLuminance, env.dark) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val lightBars = if (openedPlaylist != null && themeLuminance != null) {
            themeLuminance >= 0.42f
        } else {
            !env.dark
        }
        androidx.core.view.WindowCompat.getInsetsController(window, view)
            .isAppearanceLightStatusBars = lightBars
    }

    BackHandler(enabled = showAuth) { showAuth = false }
    BackHandler(enabled = showPlayer && !showAuth) { closePlayer() }
    BackHandler(enabled = openedPlaylist != null && !showPlayer && !showAuth) { closePlaylist() }
    BackHandler(enabled = showSettings && openedPlaylist == null && !showPlayer && !showAuth) {
        showSettings = false
    }

    LaunchedEffect(playerState.message) {
        if (playerState.message != null) {
            delay(3500)
            player.clearMessage()
        }
    }

    // 全局无方形 ripple（按压只靠缩放动画）+ 关边缘光晕（苹果 overScrollMode=never 同款）
    CompositionLocalProvider(
        LocalGlass provides env,
        LocalIndication provides NoRippleIndication,
        LocalOverscrollConfiguration provides null,
    ) {
        Box(Modifier.fillMaxSize()) {
            val tabs = remember {
                // Apple Music 五 tab 去掉广播：现在就听 / 浏览 / 资料库 / 搜索
                listOf(
                    NavTab("主页", MeloIcons.Home),
                    NavTab("发现", MeloIcons.Browse),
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
                    .layerBackdrop(sceneBackdrop),
            ) {
                Box(Modifier.fillMaxSize().layerBackdrop(bgBackdrop)) {
                    MeloBackgroundArt(artworkUrl = playerState.current?.artworkUrl)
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
                            onOpenPlaylist = { playlist -> openPlaylistUi(playlist) },
                            onSettingsClick = { showSettings = true },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                        1 -> BrowseScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onOpenPlaylist = { playlist -> openPlaylistUi(playlist) },
                            onSettingsClick = { showSettings = true },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                        2 -> LibraryScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onSettingsClick = { showSettings = true },
                            onOpenPlaylist = { playlist -> openPlaylistUi(playlist) },
                            currentStableId = playerState.current?.stableId,
                            isPlaying = playerState.isPlaying,
                        )
                        else -> SearchScreen(
                            viewModel = viewModel,
                            onPlay = { tracks, index -> player.playQueue(tracks, index) },
                            onOpenPlaylist = { playlist -> openPlaylistUi(playlist) },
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
                        MeloBackgroundArt(artworkUrl = playerState.current?.artworkUrl)
                        SettingsScreen(
                            viewModel = viewModel,
                            onLoginClick = { showAuth = true },
                            onSleepTimer = { minutes -> player.setSleepTimer(minutes) },
                            onQualityChange = { quality -> player.setQuality(quality) },
                            onNcblSyncChange = { enabled -> player.setNcblSyncEnabled(enabled) },
                        )
                        // 浮动返回钮（苹果 floating elements 式），列表在其下全屏滚动
                        Box(
                            Modifier.align(Alignment.TopEnd).statusBarsPadding()
                                .padding(end = 16.dp, top = 14.dp),
                        ) {
                            GlassIconButton(
                                MeloIcons.ChevronDown, "返回",
                                onClick = { showSettings = false }, size = 42.dp,
                            )
                        }
                    }
                }

                // 歌单页
                AnimatedVisibility(
                    visible = openedPlaylist != null,
                    enter = fadeIn(tween(300)),
                    exit = fadeOut(tween(200)),
                ) {
                    val playlist = openedPlaylist
                    if (playlist != null) {
                        Box(Modifier.fillMaxSize()) {
                            PlaylistScreen(
                                viewModel = viewModel,
                                playlist = playlist,
                                onBack = { closePlaylist() },
                                onThemeColor = { playlistTheme = it },
                                onPlay = { tracks, index -> player.playQueue(tracks, index) },
                                onPlayNext = { player.playNext(it) },
                                onEnqueue = { player.enqueue(it) },
                                currentStableId = playerState.current?.stableId,
                                isPlaying = playerState.isPlaying,
                            )
                        }
                    }
                }
            }

            // 歌单封面飞行层：源卡 bounds → 头图全幅（宽×宽/0.78），圆角 24→0
            val plSrc = PlaylistMorphOrigin.origin?.takeIf {
                it.width > 1f && it.height > 1f &&
                    it.left.isFinite() && it.top.isFinite()
            }
            val plCover = (openedPlaylist?.coverUrl ?: PlaylistMorphOrigin.coverUrl)
                ?.takeIf { it.isNotBlank() }
                ?.let { url ->
                    // 与源卡同一 URL（缓存命中），不换 param 尺寸防飞行中重载闪跳
                    url.replaceFirst("http://", "https://")
                }
            if (openedPlaylist != null && plSrc != null && plCover != null &&
                (playlistMorph.value < 0.99f || playlistClosing)
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val p = playlistMorph.value.coerceIn(0f, 1f)
                    val targetW = with(density) { maxWidth.toPx() }
                    val targetH = targetW / 0.78f
                    val wPx = lerp(plSrc.width, targetW, p)
                    val hPx = lerp(plSrc.height, targetH, p)
                    AsyncImage(
                        model = plCover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    lerp(plSrc.left, 0f, p).toInt(),
                                    lerp(plSrc.top, 0f, p).toInt(),
                                )
                            }
                            .size(
                                width = with(density) { wPx.toDp() },
                                height = with(density) { hPx.toDp() },
                            )
                            .clip(RoundedCornerShape(lerp(PlaylistMorphOrigin.originRadiusDp, 0f, p).dp)),
                    )
                }
            }

            // 浮层：迷你播放器 + 胶囊（采样场景层）
            AnimatedVisibility(
                // 关闭 morph 期间迷你播放器先淡入到最终位置，封面缩回落到它上面
                visible = !showPlayer || playerClosing,
                enter = fadeIn(tween(260)),
                // 只淡出不下滑：源封面位置不动，飞行层首帧与迷你封面严丝合缝
                exit = fadeOut(tween(200)),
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
                        onOpen = { openPlayer() },
                        onArtworkBounds = { miniArtworkBounds = it },
                    )
                    BottomNavigationCapsule(
                        tabs = tabs,
                        position = {
                            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                .coerceIn(0f, tabs.lastIndex.toFloat())
                        },
                        settledIndex = pagerState.currentPage,
                        onSelect = { index ->
                            animateToPage(index)
                        },
                        onDragPosition = { pos ->
                            val anchor = pos.roundToInt().coerceIn(0, tabs.lastIndex)
                            val fraction = (pos - anchor).coerceIn(-0.5f, 0.5f)
                            scope.launch {
                                runCatching { pagerState.scrollToPage(anchor, fraction) }
                            }
                        },
                        tint = if (openedPlaylist != null) playlistTheme else null,
                        avatarUrl = account?.avatarUrl,
                        onAccountClick = { showAuth = true },
                    )
                }
            }

            // 播放页：封面从迷你播放器源位置飞行放大（松果 PlayerCoverMotion 等效），
            // 背景/控件随 morph progress 淡入，不再整页生硬上滑
            AnimatedVisibility(
                visible = showPlayer,
                enter = fadeIn(tween(320)),
                exit = fadeOut(tween(120)),
            ) {
                NowPlayingScreen(
                    viewModel = viewModel, player = player,
                    onClose = { closePlayer() },
                    // 背景/控件透明度跟 morph 走：展开淡入、关闭缩回时淡出
                    modifier = Modifier.graphicsLayer {
                        alpha = playerMorph.value.coerceIn(0f, 1f)
                    },
                    onCoverBounds = { bigCoverBounds = it },
                )
            }

            // 飞行封面层：源 bounds → 播放页大封面位置/尺寸/圆角插值
            val morphSrc = (morphSourceBounds ?: miniArtworkBounds)?.takeIf {
                it.width > 1f && it.height > 1f && it.left.isFinite() && it.top.isFinite()
            }
            val morphArtwork = playerState.current?.artworkUrl
            if (showPlayer && morphSrc != null && morphArtwork != null && playerMorph.value < 0.99f) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val p = playerMorph.value.coerceIn(0f, 1f)
                    // 大封面真实 bounds（NowPlaying 回报）优先，估算兜底
                    val big = (morphTargetBounds ?: bigCoverBounds)?.takeIf {
                        it.width > 1f && it.height > 1f && it.left.isFinite() && it.top.isFinite()
                    }
                    // 暂停时大封面 scale 0.88，飞行目标按缩放后 bounds 落位，末帧不跳
                    val coverScale = if (playerState.isPlaying) 1f else 0.88f
                    val rawTargetSize = big?.width ?: with(density) { (maxWidth - 40.dp).toPx() }
                    val targetSizePx = rawTargetSize * coverScale
                    val targetX = (big?.left ?: with(density) { 20.dp.toPx() }) +
                        rawTargetSize * (1f - coverScale) / 2f
                    val targetY = (big?.top ?: ((with(density) { maxHeight.toPx() } - rawTargetSize) / 2f -
                        with(density) { 70.dp.toPx() })) + rawTargetSize * (1f - coverScale) / 2f
                    val sizePx = lerp(morphSrc.width, targetSizePx, p)
                    val xPx = lerp(morphSrc.left, targetX, p)
                    val yPx = lerp(morphSrc.top, targetY, p)
                    AsyncImage(
                        model = morphArtwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .offset { IntOffset(xPx.toInt(), yPx.toInt()) }
                            .size(with(density) { sizePx.toDp() })
                            .clip(RoundedCornerShape(lerp(12f, 28f, p).dp)),
                    )
                }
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
                        .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                    shape = CircleShape,
                    role = GlassRole.Popover,
                    sampling = GlassSampling.Chrome,
                    onClick = { player.clearMessage() },
                ) {
                    Text(
                        playerState.message.orEmpty(),
                        color = onGlassColor(), fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
                        // 键盘弹出时弹层随之上移，不被 adjustResize 顶没
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                        // 弹层容器消费全部点击，scrim 只响应弹层外区域；
                        // 否则输入框/空白处点击穿透到全屏 scrim 直接关闭
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {},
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

