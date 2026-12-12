package io.github.h1son5633.melo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import io.github.h1son5633.melo.data.model.Track
import io.github.h1son5633.melo.ui.glass.GlassCircleButton
import io.github.h1son5633.melo.ui.glass.GlassRole
import io.github.h1son5633.melo.ui.glass.GlassSurface
import io.github.h1son5633.melo.ui.glass.LocalGlass
import io.github.h1son5633.melo.ui.glass.MeloIcons
import io.github.h1son5633.melo.ui.glass.meloGlass
import io.github.h1son5633.melo.ui.glass.onGlassColor
import io.github.h1son5633.melo.ui.glass.rememberPressPulse
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.tanh
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class NavTab(val label: String, val icon: ImageVector)

/**
 * 悬浮玻璃胶囊底栏（规格 §4.1）。手感移植 MusicOne BottomNavigationCapsule：
 * - 连续浮点位置以 Pager 为真相源，透镜药丸双层标签 + 裁切遮罩绘制
 *   （图标/文字逐像素切换选中色，不是颜色插值）；
 * - 三个独立弹簧：拖动跟随 damping 0.9/stiffness 1024、按下鼓起
 *   0.593/311、果冻拉伸 0.16·tanh(页速/2) 配 0.4/100 回收、停 80ms 归零；
 * - 手写方向锁定手势 + VelocityTracker，松手按 600dp/s 甩动阈值结算
 *   （速度符号已按胶囊拖动方向修正）；
 * - 滚动收起为 60dp 圆，进度在 layout/draw 阶段读取；
 * - 四个 tab（现在就听/浏览/资料库/搜索）同处一条悬浮胶囊，最右独立账号头像圆钮，松果底栏形态。
 */
@Composable
fun BottomNavigationCapsule(
    tabs: List<NavTab>,
    position: () -> Float,
    settledIndex: Int,
    onSelect: (Int) -> Unit,
    onDragPosition: (Float) -> Unit,
    tint: Color? = null,
    avatarUrl: String?,
    onAccountClick: () -> Unit,
    collapsed: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val env = LocalGlass.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val dragAnim = remember { Animatable(0f) }
    val pressAnim = remember { Animatable(0f) }
    val jellyAnim = remember { Animatable(0f) }
    var dragTarget by remember { mutableStateOf<Float?>(null) }
    var dragActive by remember { mutableStateOf(false) }

    val collapseProgress = remember { Animatable(0f) }
    LaunchedEffect(collapsed) {
        if (env.reduceMotion) collapseProgress.snapTo(if (collapsed) 1f else 0f)
        else collapseProgress.animateTo(
            if (collapsed) 1f else 0f,
            spring(dampingRatio = 0.86f, stiffness = 320f),
        )
    }

    val visualPosition: () -> Float = {
        if (dragActive) dragAnim.value else dragTarget ?: position()
    }

    // 跟随弹簧：只有一个收集器，新目标自动取消旧动画（MusicOne 同款）
    LaunchedEffect(Unit) {
        snapshotFlow { dragTarget }.collectLatest { target ->
            if (target != null) {
                dragAnim.animateTo(
                    target,
                    if (env.reduceMotion) snap() else spring(dampingRatio = 0.9f, stiffness = 1024f),
                )
            }
        }
    }
    // 拖动期间把弹簧滞后后的透镜位置喂给 Pager，页面与药丸一起追手指
    LaunchedEffect(Unit) {
        snapshotFlow { if (dragActive) dragAnim.value else null }.collect { pos ->
            if (pos != null) onDragPosition(pos)
        }
    }
    // 果冻拉伸：监听视觉位置速度（点按切页滑动同样产生果冻）
    LaunchedEffect(env.reduceMotion) {
        if (env.reduceMotion) {
            jellyAnim.snapTo(0f)
            return@LaunchedEffect
        }
        var lastPos = visualPosition()
        var lastTime = System.nanoTime()
        var decayJob: kotlinx.coroutines.Job? = null
        snapshotFlow { visualPosition() }.collect { pos ->
            val now = System.nanoTime()
            val dt = ((now - lastTime) / 1_000_000_000f).coerceAtLeast(0.001f)
            val velocity = abs(pos - lastPos) / dt
            lastPos = pos
            lastTime = now
            val target = 0.16f * tanh(velocity / 2f)
            decayJob?.cancel()
            scope.launch {
                jellyAnim.animateTo(target, spring(dampingRatio = 0.4f, stiffness = 100f))
            }
            decayJob = scope.launch {
                delay(80)
                jellyAnim.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 100f))
            }
        }
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f).height(60.dp)) {
            val fullWidth = maxWidth
            val capsuleWidth = lerp(fullWidth.value, 60f, collapseProgress.value).dp
            val segmentWidth = (fullWidth - 8.dp) / tabs.size

            Box(
                modifier = Modifier
                    .width(capsuleWidth)
                    .height(60.dp)
                    .graphicsLayer {
                        val p = pressAnim.value
                        scaleX = 1f + 0.012f * p
                        scaleY = 1f + 0.025f * p
                    }
                    .meloGlass(
                        shape = CircleShape,
                        role = GlassRole.Shell,
                        thickness = { 1f + 0.13f * pressAnim.value },
                        tint = tint,
                    ),
            ) {
                // 透镜药丸：真玻璃（Lens 配方），位置/拉伸在 graphicsLayer 阶段读
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp, top = 4.dp)
                        .width(segmentWidth)
                        .height(52.dp)
                        .graphicsLayer {
                            val pos = visualPosition().coerceIn(0f, tabs.lastIndex.toFloat())
                            val stretch = jellyAnim.value.coerceIn(-0.08f, 0.22f)
                            val swell = pressAnim.value.coerceIn(0f, 1f)
                            translationX = pos * segmentWidth.toPx()
                            scaleX = 1f + stretch + swell * 6.dp.toPx() / size.width
                            scaleY = 1f - 0.3f * stretch + swell * 4.dp.toPx() / size.height
                            alpha = 1f - collapseProgress.value
                        }
                        .meloGlass(
                            shape = CircleShape,
                            role = GlassRole.Lens,
                            thickness = { 0.63f + 0.88f * pressAnim.value },
                        ),
                )

                // 双层标签 + 裁切遮罩（MusicOne NavigationCapsuleSelection）
                val pillPath: (androidx.compose.ui.geometry.Size) -> Path = { size ->
                    val pos = visualPosition().coerceIn(0f, tabs.lastIndex.toFloat())
                    val itemW = size.width / tabs.size
                    val stretch = jellyAnim.value.coerceIn(-0.08f, 0.22f)
                    val swell = pressAnim.value.coerceIn(0f, 1f)
                    val growX = itemW * stretch / 2f + swell * 3f * density.density
                    val growY = swell * 2f * density.density - size.height * stretch * 0.3f / 2f
                    val bounds = Rect(
                        left = itemW * pos - growX,
                        top = -growY,
                        right = itemW * (pos + 1) + growX,
                        bottom = size.height + growY,
                    )
                    Path().apply {
                        addRoundRect(RoundRect(bounds, CornerRadius(size.height / 2f)))
                    }
                }
                // 下层：未选中色，药丸覆盖处挖掉
                Row(
                    modifier = Modifier
                        .width(fullWidth)
                        .fillMaxHeight()
                        .padding(4.dp)
                        .graphicsLayer { alpha = 1f - collapseProgress.value }
                        .drawWithContent {
                            clipPath(pillPath(size), ClipOp.Difference) { this@drawWithContent.drawContent() }
                        },
                ) {
                    tabs.forEach { tab ->
                        TabLabel(tab, active = false, modifier = Modifier.weight(1f))
                    }
                }
                // 上层：只露出药丸内的选中色标签
                Row(
                    modifier = Modifier
                        .width(fullWidth)
                        .fillMaxHeight()
                        .padding(4.dp)
                        .graphicsLayer { alpha = 1f - collapseProgress.value }
                        .drawWithContent {
                            clipPath(pillPath(size), ClipOp.Intersect) { this@drawWithContent.drawContent() }
                        },
                ) {
                    tabs.forEachIndexed { index, tab ->
                        TabLabel(
                            tab, active = true,
                            modifier = Modifier.weight(1f).semantics {
                                role = Role.Tab
                                selected = index == settledIndex
                            },
                        )
                    }
                }
                // 收起态：只显示当前页图标
                Box(
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = collapseProgress.value },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tabs[settledIndex.coerceIn(0, tabs.lastIndex)].icon, null,
                        tint = onGlassColor(), modifier = Modifier.size(24.dp),
                    )
                }

                // 手势层：按下即鼓起，方向锁定，速度采样，松手结算
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(tabs.size, collapsed) {
                            val slop = viewConfiguration.touchSlop
                            val flingThresholdPx = 600f * density.density
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (collapsed) {
                                    onExpand()
                                    return@awaitEachGesture
                                }
                                scope.launch {
                                    pressAnim.animateTo(
                                        1f,
                                        if (env.reduceMotion) snap()
                                        else spring(dampingRatio = 0.593f, stiffness = 311f),
                                    )
                                }
                                val tracker = VelocityTracker()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                val startPosition = position()
                                val travelPx = (size.width - 8f * density.density) / tabs.size
                                var totalX = 0f
                                var totalY = 0f
                                var dragging = false
                                var up = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        tracker.addPosition(change.uptimeMillis, change.position)
                                        if (!change.pressed) {
                                            up = true
                                            break
                                        }
                                        val delta = change.positionChange()
                                        totalX += delta.x
                                        totalY += delta.y
                                        if (!dragging) {
                                            val horizontal = abs(totalX) > 2f * slop &&
                                                abs(totalX) > 1.5f * abs(totalY)
                                            val vertical = abs(totalY) > slop &&
                                                abs(totalY) >= 1.25f * abs(totalX)
                                            if (vertical) break
                                            if (horizontal) {
                                                dragging = true
                                                dragActive = true
                                                scope.launch { dragAnim.snapTo(startPosition) }
                                            }
                                        }
                                        if (dragging) {
                                            change.consume()
                                            val effective = totalX - sign(totalX) * slop
                                            dragTarget = (startPosition + effective / travelPx)
                                                .coerceIn(0f, tabs.lastIndex.toFloat())
                                        }
                                    }
                                } finally {
                                    scope.launch {
                                        pressAnim.animateTo(
                                            0f,
                                            if (env.reduceMotion) snap()
                                            else spring(dampingRatio = 0.593f, stiffness = 311f),
                                        )
                                    }
                                    if (dragging) {
                                        val velocityX = tracker.calculateVelocity().x
                                        val targetPos = dragTarget ?: startPosition
                                        val target = when {
                                            velocityX >= flingThresholdPx ->
                                                ceil(targetPos).toInt()
                                            velocityX <= -flingThresholdPx ->
                                                floor(targetPos).toInt()
                                            else -> targetPos.roundToInt()
                                        }.coerceIn(0, tabs.lastIndex)
                                        // 先停转发器再切页，顺序反了会卡在半页
                                        dragTarget = null
                                        dragActive = false
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(target)
                                    } else if (up) {
                                        val segment = size.width / tabs.size
                                        val index = (down.position.x / segment).toInt()
                                            .coerceIn(0, tabs.lastIndex)
                                        onSelect(index)
                                    } else {
                                        dragTarget = null
                                        dragActive = false
                                    }
                                }
                            }
                        },
                )
            }
        }

        // 最右独立账号圆钮（松果底栏同款）：同高同材质，点开账号选择/登录
        GlassCircleButton(size = 60.dp, role = GlassRole.Shell, tint = tint, onClick = onAccountClick) {
            Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                if (avatarUrl != null) {
                    AsyncImage(
                        avatarUrl, contentDescription = "账号",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(CircleShape),
                    )
                } else {
                    Icon(
                        MeloIcons.User, contentDescription = "账号",
                        tint = onGlassColor(), modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabLabel(tab: NavTab, active: Boolean, modifier: Modifier = Modifier) {
    val color = if (active) onGlassColor() else onGlassColor().copy(alpha = 0.55f)
    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, null, tint = color, modifier = Modifier.size(22.dp))
        Text(
            tab.label,
            color = color,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/**
 * 迷你播放器：胶囊上方 56dp 玻璃条（规格 §4.1）。
 * 出现/消失滑动动画、左右滑跟手切歌（48dp 阈值）、播放图标形变、
 * 底部进度细线、按钮按压脉冲。点击展开播放页。
 */
@Composable
fun MiniPlayer(
    track: Track?,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastTrack by remember { mutableStateOf<Track?>(null) }
    if (track != null) lastTrack = track
    val shown = track ?: lastTrack
    val env = LocalGlass.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var dragTotal by remember { mutableFloatStateOf(0f) }
    val (playPulse, triggerPlayPulse) = rememberPressPulse()
    val (nextPulse, triggerNextPulse) = rememberPressPulse()

    AnimatedVisibility(
        visible = track != null,
        enter = slideInVertically(
            animationSpec = if (env.reduceMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 320f),
            initialOffsetY = { it },
        ) + fadeIn(tween(240)),
        exit = slideOutVertically(
            animationSpec = tween(260, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            targetOffsetY = { it },
        ) + fadeOut(tween(200)),
        modifier = modifier,
    ) {
        if (shown == null) return@AnimatedVisibility
        Column {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(56.dp)
                    .graphicsLayer {
                        translationX = offsetX.value * 0.55f
                        alpha = 1f - (abs(offsetX.value) / 600f).coerceIn(0f, 0.35f)
                    },
                shape = CircleShape,
                role = GlassRole.Shell,
                onClick = onOpen,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp)
                        .pointerInput(shown.stableId) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragTotal = 0f },
                                onDragEnd = {
                                    val threshold = 48f * density
                                    when {
                                        dragTotal <= -threshold -> onNext()
                                        dragTotal >= threshold -> onPrevious()
                                    }
                                    dragTotal = 0f
                                    scope.launch {
                                        offsetX.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.82f, stiffness = 420f),
                                        )
                                    }
                                },
                                onDragCancel = {
                                    dragTotal = 0f
                                    scope.launch { offsetX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragTotal += dragAmount
                                    scope.launch { offsetX.snapTo(dragTotal) }
                                },
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedContent(
                        targetState = shown.artworkUrl,
                        transitionSpec = {
                            (fadeIn(tween(260)) + scaleIn(tween(300), initialScale = 0.85f))
                                .togetherWith(fadeOut(tween(180)))
                        },
                        label = "mini-artwork",
                    ) { artwork ->
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (artwork != null) {
                                AsyncImage(
                                    artwork, null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(38.dp),
                                )
                            } else {
                                Icon(MeloIcons.Music, null, tint = onGlassColor(), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = shown.title to shown.artists,
                            transitionSpec = {
                                (fadeIn(tween(240)) + slideInVertically(tween(280)) { it / 3 })
                                    .togetherWith(fadeOut(tween(160)))
                            },
                            label = "mini-title",
                        ) { (title, artists) ->
                            Column {
                                Text(
                                    title, color = onGlassColor(), fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    artists, color = onGlassColor().copy(alpha = 0.62f), fontSize = 12.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.size(42.dp)
                            .graphicsLayer {
                                val s = 1f - 0.16f * playPulse.value
                                scaleX = s
                                scaleY = s
                            }
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.68f))
                                    .togetherWith(
                                        fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.68f),
                                    )
                            },
                            label = "mini-play-icon",
                        ) { playing ->
                            Icon(
                                if (playing) MeloIcons.Pause else MeloIcons.Play,
                                contentDescription = if (playing) "暂停" else "播放",
                                tint = onGlassColor(),
                                modifier = Modifier.size(27.dp),
                            )
                        }
                        Box(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown()
                                    triggerPlayPulse()
                                    onTogglePlay()
                                }
                            },
                        )
                    }
                    Box(
                        modifier = Modifier.size(42.dp)
                            .graphicsLayer {
                                val s = 1f - 0.16f * nextPulse.value
                                scaleX = s
                                scaleY = s
                                translationX = 5.dp.toPx() * nextPulse.value
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            MeloIcons.Next, contentDescription = "下一首",
                            tint = onGlassColor(), modifier = Modifier.size(25.dp),
                        )
                        Box(
                            Modifier.fillMaxSize().pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown()
                                    triggerNextPulse()
                                    onNext()
                                }
                            },
                        )
                    }
                }
                // 底部进度细线
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 28.dp, end = 28.dp, bottom = 3.dp)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(CircleShape),
                ) {
                    Box(
                        Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                            .background(onGlassColor().copy(alpha = 0.55f), CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
