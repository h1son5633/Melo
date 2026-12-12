package io.github.h1son5633.melo.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.drawable.BitmapDrawable
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.player.PlayMode
import io.github.h1son5633.melo.player.PlayerController
import io.github.h1son5633.melo.ui.MainViewModel
import io.github.h1son5633.melo.ui.components.TrackRow
import io.github.h1son5633.melo.ui.glass.GlassIconButton
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSlider
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.GlassTokens
import io.github.h1son5633.melo.ui.glass.LocalGlass
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.formatDuration
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.rememberPressPulse
import io.github.h1son5633.melo.ui.glass.secondaryGlassColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 播放页（规格 §4.3）：放大模糊封面背景（自有 backdrop 采样层，玻璃控件
 * 实时折射封面色）、方形封面播放/暂停缩放弹簧、切歌交叉淡入、下滑跟手关闭、
 * 歌词居中滚动高亮、队列玻璃弹层、音质玻璃菜单。
 */
@Composable
fun NowPlayingScreen(
    viewModel: MainViewModel,
    player: PlayerController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onCoverBounds: (Rect) -> Unit = {},
) {
    val env = LocalGlass.current
    val state by player.state.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val track = state.current
    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var showTranslation by remember { mutableStateOf(true) }
    val isFavorite = track != null && favorites.any { it.stableId == track.stableId }

    val playerBackdrop = rememberLayerBackdrop()
    // 松果播放页背景：取色压暗 ambient + 按封面亮度 risk 自适应 wash，文字固定白系
    val context = LocalContext.current
    var ambient by remember(track?.artworkUrl) { mutableStateOf(Color(0xFF1D4348)) }
    var washRisk by remember(track?.artworkUrl) { mutableFloatStateOf(0.5f) }
    LaunchedEffect(track?.artworkUrl) {
        val url = track?.artworkUrl ?: return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context).data(url)
                    .allowHardware(false).size(128, 128).build()
                val result = ImageLoader(context).execute(request) as? SuccessResult
                (result?.image as? BitmapDrawable)?.bitmap
            }.getOrNull()
        } ?: return@LaunchedEffect
        val (color, risk) = withContext(Dispatchers.Default) {
            val palette = runCatching { Palette.from(bitmap).generate() }.getOrNull()
            val swatch = palette?.vibrantSwatch ?: palette?.dominantSwatch
            val base = swatch?.let { Color(it.rgb) } ?: Color(0xFF1D4348)
            // 32x32 采样亮度：全图均值与底部 1/4 均值取大，smoothstep(0.18..0.60)
            val small = android.graphics.Bitmap.createScaledBitmap(bitmap, 32, 32, true)
            var sum = 0.0; var bottomSum = 0.0
            for (y in 0 until 32) for (x in 0 until 32) {
                val lum = Color(small.getPixel(x, y)).luminance().toDouble()
                sum += lum
                if (y >= 24) bottomSum += lum
            }
            val mean = maxOf(sum / 1024.0, bottomSum / 256.0)
            val r = ((mean - 0.18) / (0.60 - 0.18)).coerceIn(0.0, 1.0)
            val smooth = (r * r * (3 - 2 * r)).toFloat()
            // ambient 压到相对亮度约 0.07（松果 artworkBackgroundColor 等效）
            var c = base
            var guard = 0
            while (c.luminance() > 0.09f && guard++ < 24) {
                c = Color(c.red * 0.86f, c.green * 0.86f, c.blue * 0.86f)
            }
            c to smooth
        }
        ambient = color
        washRisk = risk
    }
    val ambientAnim by animateColorAsState(ambient, tween(600), label = "player-ambient")
    val riskAnim by animateFloatAsState(washRisk, tween(600), label = "player-risk")
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val density = LocalDensity.current
    var pageHeightPx by remember { mutableFloatStateOf(0f) }
    val velocityTracker = remember { VelocityTracker() }
    var dismissing by remember { mutableStateOf(false) }

    // 关闭走反向 morph（大封面缩回迷你封面，MeloApp playerMorph 1→0），
    // 不再整页下滑滑出。下拉只是触发手势：松果 PlayerSurfaceMotion 橡胶带预览，
    // 预览最多挪行程 10%（UiLayerSpec.PlayerPullPreviewMax）、阻尼比 0.65、
    // 松手阈值行程 14%、速度投影 0.16s、甩速 ≥1.15×行程/秒。
    var rawDragPx by remember { mutableFloatStateOf(0f) }
    fun previewOffset(rawPx: Float, travelPx: Float): Float {
        if (!rawPx.isFinite() || rawPx <= 0f) return 0f
        val threshold = (travelPx * 0.14f).coerceAtLeast(1f)
        val scale = (threshold * 0.65f).coerceAtLeast(1f)
        val ratio = rawPx / scale
        // 松果 playerPullPreviewProgress 原式：0.10 * ratio/(1+ratio)
        return travelPx * 0.10f * (ratio / (1f + ratio))
    }
    fun dismissWithSlide() {
        if (dismissing) return
        dismissing = true
        onClose()
    }

    LaunchedEffect(track?.stableId) {
        if (track != null) viewModel.loadLyrics(track)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragOffset.value
                // 预览上限 10% 行程，p 归一到预览满格做轻微缩放/淡出
                val p = (dragOffset.value / ((if (pageHeightPx > 0f) pageHeightPx else 2400f) * 0.10f))
                    .coerceIn(0f, 1f)
                val s = 1f - 0.03f * p
                scaleX = s
                scaleY = s
                alpha = 1f - 0.12f * p
            }
            .onSizeChanged { pageHeightPx = it.height.toFloat() }
            // 队列/歌词面板内纵向滑动归列表本身，不触发整页下拉关闭
            .pointerInput(showQueue, showLyrics) {
                if (showQueue || showLyrics) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        rawDragPx = 0f
                    },
                    onDragEnd = {
                        val velocity = velocityTracker.calculateVelocity().y
                        val travel = if (pageHeightPx > 0f) pageHeightPx else 2400f
                        // 松果 releaseTarget：原始拖距投影过 14% 阈值或甩速够大则关闭（缩回 morph）
                        val projected = rawDragPx + velocity * 0.16f
                        rawDragPx = 0f
                        if (projected >= travel * 0.14f || velocity >= travel * 1.15f) {
                            dismissWithSlide()
                        } else {
                            scope.launch {
                                dragOffset.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.86f, stiffness = 380f),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        rawDragPx = 0f
                        scope.launch {
                            dragOffset.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 380f))
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (!dismissing && (rawDragPx > 0f || dragAmount > 0f)) {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            // 原始拖距累计，显示位移走橡胶带预览（上限行程 10%），不再 1:1 跟手拖走整页
                            rawDragPx = (rawDragPx + dragAmount).coerceAtLeast(0f)
                            val travel = if (pageHeightPx > 0f) pageHeightPx else 2400f
                            scope.launch { dragOffset.snapTo(previewOffset(rawDragPx, travel)) }
                        }
                    },
                )
            },
    ) {
        // 背景采样层（松果 ImmersiveArtworkBackground 等效）：暗 ambient 底 +
        // 重模糊封面 + 黑罩 + 按亮度 risk 自适应 wash；固定暗舞台，文字白系
        Box(Modifier.fillMaxSize().layerBackdrop(playerBackdrop)) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(ambientAnim, Color(
                            ambientAnim.red * 0.92f, ambientAnim.green * 0.92f, ambientAnim.blue * 0.92f,
                        )),
                    ),
                ),
            )
            AnimatedContent(
                targetState = track?.artworkUrl,
                transitionSpec = { fadeIn(tween(600)).togetherWith(fadeOut(tween(600))) },
                label = "player-bg",
            ) { artwork ->
                Box(Modifier.fillMaxSize()) {
                    if (artwork != null) {
                        AsyncImage(
                            model = artwork, contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                scaleX = 1.12f; scaleY = 1.12f
                            }.blur(48.dp),
                        )
                    }
                    // 第一道黑罩（松果停靠点）
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.02f),
                                0.37f to Color.Black.copy(alpha = 0.03f),
                                0.68f to Color.Black.copy(alpha = 0.08f),
                                1f to Color.Black.copy(alpha = 0.22f),
                            ),
                        ),
                    )
                }
            }
            // 第二道 wash：暗 ambient 色，alpha 随封面亮度 risk 在暗/亮封面间插值
            fun washAlpha(dark: Float, bright: Float) = dark + (bright - dark) * riskAnim
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0.60f to ambientAnim.copy(alpha = washAlpha(0.01f, 0.01f)),
                        0.68f to ambientAnim.copy(alpha = washAlpha(0.07f, 0.70f)),
                        0.78f to ambientAnim.copy(alpha = washAlpha(0.10f, 0.75f)),
                        0.86f to ambientAnim.copy(alpha = washAlpha(0.13f, 0.84f)),
                        0.94f to ambientAnim.copy(alpha = washAlpha(0.15f, 0.88f)),
                        1f to ambientAnim.copy(alpha = washAlpha(0.16f, 0.88f)),
                    ),
                ),
            )
        }

        CompositionLocalProvider(LocalGlass provides env.copy(dark = true)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ControlButton(
                    MeloIcons.ChevronDown, "关闭", 42.dp, 26.dp, playerBackdrop, shiftX = 0f,
                    onClick = { dismissWithSlide() },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        showLyrics -> "歌词"
                        showQueue -> "播放队列"
                        else -> "正在播放"
                    },
                    color = onGlassColor().copy(alpha = 0.85f),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(42.dp))
            }

            if (track == null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("还没有在播的歌", color = onGlassColor(), fontSize = 18.sp)
                }
                return@Column
            }

            Spacer(Modifier.height(18.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = when {
                        showLyrics -> 1
                        showQueue -> 2
                        else -> 0
                    },
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = 0.96f))
                            .togetherWith(fadeOut(tween(180)) + scaleOut(tween(220), targetScale = 0.98f))
                    },
                    label = "player-panel",
                ) { panel ->
                    when (panel) {
                        1 -> LyricsView(
                            viewModel = viewModel,
                            positionMs = state.positionMs,
                            showTranslation = showTranslation,
                            onToggleTranslation = { showTranslation = !showTranslation },
                            onSeek = { player.seekTo(it) },
                        )
                        2 -> QueueView(
                            queue = state.queue,
                            currentIndex = state.currentIndex,
                            isPlaying = state.isPlaying,
                            backdrop = playerBackdrop,
                            onPlayIndex = { player.playQueue(state.queue, it) },
                            onRemove = { player.removeQueueItem(it) },
                        )
                        else -> CoverArt(
                            track = track,
                            isPlaying = state.isPlaying,
                            onCoverBounds = onCoverBounds,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = track.title to track.artists,
                        transitionSpec = {
                            (fadeIn(tween(280)) + slideInVertically(tween(320)) { it / 3 })
                                .togetherWith(fadeOut(tween(180)))
                        },
                        label = "player-title",
                    ) { (title, artists) ->
                        Column {
                            Text(
                                title, color = onGlassColor(), fontSize = 23.sp,
                                fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                artists, color = secondaryGlassColor(), fontSize = 16.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                val heartScale by animateFloatAsState(
                    targetValue = if (isFavorite) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 420f),
                    label = "heart-scale",
                )
                Box(
                    Modifier.graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    },
                ) {
                    ControlButton(
                        icon = if (isFavorite) MeloIcons.HeartFilled else MeloIcons.Heart,
                        description = "喜欢", size = 44.dp, iconSize = 26.dp,
                        backdrop = playerBackdrop, shiftX = 0f,
                        tint = if (isFavorite) Color(0xFFFF375F) else null,
                    ) { viewModel.toggleFavorite(track) }
                }
            }

            Spacer(Modifier.height(14.dp))
            var scrubbing by remember { mutableStateOf(false) }
            var scrubValue by remember { mutableFloatStateOf(0f) }
            GlassSlider(
                value = if (scrubbing) scrubValue else state.positionMs.toFloat(),
                onValueChange = { value ->
                    scrubbing = true
                    scrubValue = value
                },
                valueRange = 0f..effectiveDurationMs(state.durationMs, track).coerceAtLeast(1L).toFloat(),
                onValueChangeFinished = {
                    player.seekTo(scrubValue.toLong())
                    scrubbing = false
                },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    formatDuration(if (scrubbing) scrubValue.toLong() else state.positionMs),
                    color = secondaryGlassColor(), fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "-${formatDuration((effectiveDurationMs(state.durationMs, track) - state.positionMs).coerceAtLeast(0L))}",
                    color = secondaryGlassColor(), fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlButton(
                    MeloIcons.Quality, "音质", 48.dp, 24.dp, playerBackdrop, shiftX = 0f,
                    tint = if (showQuality) GlassTokens.accent else null,
                ) { showQuality = !showQuality }
                ControlButton(MeloIcons.Previous, "上一首", 64.dp, 36.dp, playerBackdrop, shiftX = -7f) {
                    player.previous()
                }
                Box(
                    modifier = Modifier.size(76.dp).clip(CircleShape)
                        .clickable(
                            interactionSource = remember {
                                androidx.compose.foundation.interaction.MutableInteractionSource()
                            },
                            indication = null,
                        ) { player.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = state.isPlaying,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(tween(200), initialScale = 0.68f))
                                        .togetherWith(
                                            fadeOut(tween(100)) + scaleOut(tween(140), targetScale = 0.68f),
                                        )
                                },
                                label = "play-icon",
                            ) { playing ->
                                Icon(
                                    if (playing) MeloIcons.Pause else MeloIcons.Play,
                                    contentDescription = if (playing) "暂停" else "播放",
                                    tint = onGlassColor(),
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                    }
                }
                ControlButton(MeloIcons.Next, "下一首", 64.dp, 36.dp, playerBackdrop, shiftX = 7f) {
                    player.next()
                }
                ControlButton(
                    icon = when (state.mode) {
                        PlayMode.SHUFFLE -> MeloIcons.Shuffle
                        PlayMode.REPEAT_ONE -> MeloIcons.RepeatOne
                        PlayMode.SEQUENCE -> MeloIcons.Repeat
                    },
                    description = "播放模式", size = 48.dp, iconSize = 24.dp,
                    backdrop = playerBackdrop, shiftX = 0f,
                    tint = if (state.mode != PlayMode.SEQUENCE) GlassTokens.accent else null,
                ) {
                    val next = when (state.mode) {
                        PlayMode.SEQUENCE -> PlayMode.SHUFFLE
                        PlayMode.SHUFFLE -> PlayMode.REPEAT_ONE
                        PlayMode.REPEAT_ONE -> PlayMode.SEQUENCE
                    }
                    player.setMode(next)
                }
            }

            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 22.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BottomAction(
                        icon = MeloIcons.Lyrics, label = "歌词", active = showLyrics,
                        backdrop = playerBackdrop,
                    ) { showLyrics = !showLyrics; showQueue = false; showQuality = false }
                    BottomAction(
                        icon = MeloIcons.List, label = "队列", active = showQueue,
                        backdrop = playerBackdrop,
                    ) { showQueue = !showQueue; showLyrics = false; showQuality = false }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = showQuality,
                    enter = fadeIn(tween(200)) + scaleIn(
                        spring(dampingRatio = 0.78f, stiffness = 380f),
                        initialScale = 0.82f,
                    ) + slideInVertically(tween(260)) { it / 3 },
                    exit = fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.9f),
                    // 绝对浮层：offset 不参与布局，展开时页面元素纹丝不动
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .offset(y = (-76).dp),
                ) {
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        role = GlassRole.Popover,
                        backdropOverride = playerBackdrop,
                        // 松果 unifiedPlaybackGlassShadow 同类播放菜单强度
                        outlineStrength = 0.12f,
                    ) {
                        Row(
                            Modifier.padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("standard" to "标准", "high" to "高品质", "lossless" to "无损")
                                .forEach { (quality, label) ->
                                    val selected = state.quality == quality
                                    GlassSurface(
                                        shape = CircleShape,
                                        role = GlassRole.Card,
                                        backdropOverride = playerBackdrop,
                                        fillAlpha = if (selected) 1.6f else 0.7f,
                                        onClick = {
                                            player.setQuality(quality)
                                            viewModel.updateSettings { it.copy(quality = quality) }
                                            showQuality = false
                                        },
                                    ) {
                                        Text(
                                            label,
                                            color = if (selected) GlassTokens.accent else onGlassColor(),
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun CoverArt(track: Track, isPlaying: Boolean, onCoverBounds: (Rect) -> Unit = {}) {
    val env = LocalGlass.current
    val context = LocalContext.current
    val coverScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.88f,
        animationSpec = if (env.reduceMotion) snap()
        else spring(dampingRatio = 0.72f, stiffness = 210f),
        label = "cover-scale",
    )
    AnimatedContent(
        targetState = track,
        transitionSpec = {
            (fadeIn(tween(420)) + scaleIn(tween(460), initialScale = 0.94f))
                .togetherWith(fadeOut(tween(300)) + scaleOut(tween(340), targetScale = 1.03f))
        },
        label = "cover",
    ) { current ->
        val request = remember(current.artworkUrl) {
            current.artworkUrl?.let { ImageRequest.Builder(context).data(it).crossfade(360).build() }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(1f)
                .aspectRatio(1f)
                // 大封面真实 bounds 供关闭反向 morph 收回迷你封面（松果 CoverMotion）
                .onGloballyPositioned { onCoverBounds(it.boundsInRoot()) }
                .graphicsLayer {
                    scaleX = coverScale
                    scaleY = coverScale
                }
                .shadow(
                    elevation = if (isPlaying) 36.dp else 14.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.35f),
                )
                .clip(RoundedCornerShape(28.dp))
                .background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Color(0xFF3A4A8C), Color(0xFF7A4A9C), Color(0xFFC96A7A)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            // 占位层永远在图下：artwork 为空/加载中/失败都不会整块空白
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    MeloIcons.Music, null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(88.dp),
                )
                Text(
                    current.title, color = Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 12.dp, start = 20.dp, end = 20.dp),
                )
            }
            if (request != null) {
                AsyncImage(
                    request, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    backdrop: com.kyant.backdrop.Backdrop,
    shiftX: Float,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    // MusicOne 式：图标直接呈现，无玻璃圆底衬；按下缩放 + 方向位移保留
    val (pulse, trigger) = rememberPressPulse()
    Box(
        modifier = Modifier.size(size)
            .graphicsLayer {
                val sc = 1f - 0.14f * pulse.value
                scaleX = sc
                scaleY = sc
                translationX = shiftX * pulse.value * density
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = remember {
                    androidx.compose.foundation.interaction.MutableInteractionSource()
                },
                indication = null,
            ) { trigger(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint ?: onGlassColor(), modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun BottomAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    backdrop: com.kyant.backdrop.Backdrop,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        targetValue = if (active) GlassTokens.accent else onGlassColor(),
        animationSpec = tween(220),
        label = "bottom-action-tint",
    )
    val (pulse, trigger) = rememberPressPulse()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.size(width = 64.dp, height = 56.dp)
            .graphicsLayer {
                val sc = 1f - 0.12f * pulse.value
                scaleX = sc
                scaleY = sc
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember {
                    androidx.compose.foundation.interaction.MutableInteractionSource()
                },
                indication = null,
            ) { trigger(); onClick() },
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = tint.copy(alpha = 0.9f), fontSize = 11.sp)
    }
}

@Composable
private fun QueueView(
    queue: List<Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    backdrop: com.kyant.backdrop.Backdrop,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("队列是空的", color = secondaryGlassColor(), fontSize = 16.sp)
        }
        return
    }
    // 每行真玻璃：TrackRow GlassSurface 采 playerBackdrop（播放页背景层，
    // 与行是兄弟不自采样），松果 Card 配方；无调序按钮/手柄，只留歌曲与移除。
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentIndex.coerceIn(0, queue.lastIndex),
    )
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().verticalFadingEdges(36.dp),
        // 上下留出渐变带高度，静止时首尾行完整、滚动时行在边缘渐隐不硬切
        contentPadding = PaddingValues(vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            queue,
            key = { _, item -> item.stableId },
            contentType = { _, _ -> "queue-track" },
        ) { index, item ->
            TrackRow(
                track = item,
                isCurrent = index == currentIndex,
                isPlaying = isPlaying,
                backdropOverride = backdrop,
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(240),
                    placementSpec = spring(dampingRatio = 0.86f, stiffness = 340f),
                    fadeOutSpec = tween(180),
                ),
                onClick = { onPlayIndex(index) },
                onMore = { onRemove(index) },
                moreIcon = MeloIcons.Close,
                moreDescription = "从队列移除",
            )
        }
    }
}

/** 列表上下渐变淡出边缘：离屏合成后 DstIn 渐变遮罩，行滚到边缘渐隐。 */
private fun Modifier.verticalFadingEdges(fade: androidx.compose.ui.unit.Dp): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (size.height <= 0f) return@drawWithContent
            val f = (fade.toPx() / size.height).coerceIn(0f, 0.5f)
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    f to Color.Black,
                    1f - f to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

@Composable
private fun LyricsView(
    viewModel: MainViewModel,
    positionMs: Long,
    showTranslation: Boolean,
    onToggleTranslation: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val env = LocalGlass.current
    val lyrics by viewModel.lyrics.collectAsState()
    val listState = rememberLazyListState()
    val lines = lyrics?.lines.orEmpty()
    val currentIndex = if (lines.isEmpty()) 0
    else lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    val hasTranslation = lines.any { it.translation != null }

    LaunchedEffect(currentIndex, lines.size) {
        if (lines.isNotEmpty()) {
            val viewport = listState.layoutInfo.viewportSize.height
            listState.animateScrollToItem(
                index = currentIndex.coerceIn(0, lines.lastIndex),
                scrollOffset = -(viewport / 2 - 60),
            )
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (hasTranslation) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                GlassSurface(
                    shape = CircleShape,
                    role = GlassRole.Card,
                    fillAlpha = if (showTranslation) 1.4f else 0.8f,
                    onClick = onToggleTranslation,
                ) {
                    Text(
                        "翻译", color = onGlassColor(), fontSize = 12.sp,
                        fontWeight = if (showTranslation) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (lines.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无歌词", color = secondaryGlassColor(), fontSize = 16.sp)
            }
            return@Column
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 120.dp),
        ) {
            itemsIndexed(lines, key = { index, _ -> index }, contentType = { _, _ -> "lyric" }) { index, line ->
                val active = index == currentIndex
                val fontSize by animateFloatAsState(
                    targetValue = if (active) 21f else 16f,
                    animationSpec = if (env.reduceMotion) snap()
                    else spring(dampingRatio = 0.82f, stiffness = 320f),
                    label = "lyric-size",
                )
                val alpha by animateFloatAsState(
                    targetValue = if (active) 1f else 0.42f,
                    animationSpec = tween(300),
                    label = "lyric-alpha",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            this.alpha = alpha
                            val s = if (active) 1f else 0.97f
                            scaleX = s
                            scaleY = s
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSeek(line.timeMs) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        line.text,
                        color = onGlassColor(),
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.35f).sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    AnimatedVisibility(
                        visible = showTranslation && line.translation != null,
                        enter = fadeIn(tween(240)),
                        exit = fadeOut(tween(160)),
                    ) {
                        Text(
                            line.translation.orEmpty(),
                            color = onGlassColor().copy(alpha = 0.75f),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** 播放器还没报时长时用曲目元数据时长，避免两头都是 0:00。 */
private fun effectiveDurationMs(playerDurationMs: Long, track: Track): Long =
    if (playerDurationMs > 0L) playerDurationMs else track.durationMs
