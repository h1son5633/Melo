package io.github.h1son5633.melo.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 玻璃开关：胶囊轨道 + 玻璃圆钮，圆钮弹簧滑动（松果 GlassSwitch 手感：
 * 按下圆钮放大、拖动拉伸）。支持点按与拖动。
 */
@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val env = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 2.dp,
        animationSpec = if (env.reduceMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "switch-knob",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) GlassTokens.accent.copy(alpha = 0.72f)
        else if (env.dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f),
        animationSpec = tween(220),
        label = "switch-track",
    )
    val knobScale by animateFloatAsState(
        targetValue = if (pressed) 1.14f else 1f,
        animationSpec = if (env.reduceMotion) snap() else GlassTokens.pressSpring(),
        label = "switch-knob-scale",
    )
    Box(
        modifier = modifier
            .size(width = 54.dp, height = 32.dp)
            .meloGlass(
                shape = CircleShape,
                role = GlassRole.Card,
                tint = if (checked) GlassTokens.accent else null,
                haloScale = 0.6f,
            )
            .background(trackColor.copy(alpha = if (checked) 0.35f else 0.5f), CircleShape)
            .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
            .pointerInput(checked) {
                detectHorizontalDragGestures(
                    onDragEnd = {},
                    onHorizontalDrag = { _, dragAmount ->
                        if (dragAmount > 6f && !checked) onCheckedChange(true)
                        if (dragAmount < -6f && checked) onCheckedChange(false)
                    },
                )
            },
    ) {
        GlassSurface(
            modifier = Modifier
                .offset(x = knobOffset, y = 2.dp)
                .size(28.dp)
                .graphicsLayer {
                    scaleX = knobScale
                    scaleY = knobScale
                },
            shape = CircleShape,
            role = GlassRole.Lens,
            haloScale = 0.8f,
        ) {}
    }
}

/**
 * 进度/滑块（松果 AppleMusicProgressBar 移植）：相对抓取偏移——按下不跳到
 * 手指位置，只按拖动增量走；轨道 5dp→8.5dp 微增；把手 40×24dp 玻璃液滴
 * 透镜，按下 spring(damping 0.62, stiffness 440) 浮起，速度拉伸上限 0.24、
 * 边缘挤压+震动；拖动只改预览值，松手才 onValueChangeFinished 提交。
 */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val env = LocalGlass.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var stretch by remember { mutableFloatStateOf(0f) }
    var atEdge by remember { mutableStateOf(false) }
    val externalFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val fraction = if (dragging) dragFraction else externalFraction
    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 8.5.dp else 5.dp,
        animationSpec = if (env.reduceMotion) snap()
        else spring(dampingRatio = 0.62f, stiffness = 440f),
        label = "slider-track",
    )
    val lift by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = if (env.reduceMotion) snap()
        else spring(dampingRatio = 0.62f, stiffness = 440f),
        label = "slider-lift",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        // 相对抓取：从当前进度起算，不跳到手指位置
                        dragging = true
                        dragFraction = externalFraction
                        atEdge = dragFraction <= 0f || dragFraction >= 1f
                    },
                    onDragEnd = {
                        dragging = false
                        stretch = 0f
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = { dragging = false; stretch = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount / size.width
                        val next = (dragFraction + delta).coerceIn(0f, 1f)
                        // 速度拉伸（上限 0.24）+ 边缘挤压
                        stretch = (delta * 6f).coerceIn(-0.24f, 0.24f)
                        val edge = next <= 0f || next >= 1f
                        if (edge && !atEdge) {
                            haptics.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                            )
                        }
                        atEdge = edge
                        dragFraction = next
                        onValueChange(valueRange.start + dragFraction * span)
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(trackHeight).clip(CircleShape)
                .background(Color.White.copy(alpha = if (env.dark) 0.22f else 0.38f)),
        )
        Box(
            modifier = Modifier.fillMaxWidth(fraction).height(trackHeight).clip(CircleShape)
                .background(onGlassColor().copy(alpha = 0.88f)),
        )
        // 40×24dp 玻璃液滴把手：按下浮起 + 速度拉伸，静止时收成小点
        Box(modifier = Modifier.fillMaxWidth(fraction), contentAlignment = Alignment.CenterEnd) {
            GlassSurface(
                modifier = Modifier
                    .offset(x = 20.dp)
                    .size(width = 40.dp, height = 24.dp)
                    .graphicsLayer {
                        val s = 0.45f + 0.55f * lift
                        scaleX = s * (1f + stretch)
                        scaleY = s * (1f - kotlin.math.abs(stretch) * 0.35f)
                        alpha = 0.35f + 0.65f * lift
                    },
                shape = CircleShape,
                role = GlassRole.Lens,
                haloScale = 0.7f,
            ) {}
        }
    }
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier = modifier.height(36.dp),
        shape = CircleShape,
        fillAlpha = if (selected) 1.5f else 0.85f,
        haloScale = 0.6f,
        onClick = onClick,
    ) {
        Box(Modifier.padding(horizontal = 16.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Text(
                text, color = onGlassColor(),
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

/**
 * 玻璃分段控件：选中药丸弹簧滑动（不是瞬间跳格），文字颜色/字重随选中过渡。
 */
@Composable
fun GlassSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdropOverride: com.kyant.backdrop.Backdrop? = null,
) {
    val env = LocalGlass.current
    GlassSurface(modifier = modifier.height(42.dp), shape = CircleShape, pressScale = 0.012f, haloScale = 0.7f, backdropOverride = backdropOverride) {
        BoxWithConstraints(Modifier.padding(4.dp).fillMaxWidth().fillMaxHeight()) {
            val segmentWidth = maxWidth / options.size.coerceAtLeast(1)
            val pillOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = if (env.reduceMotion) snap()
                else spring(dampingRatio = 0.82f, stiffness = 420f),
                label = "segmented-pill",
            )
            GlassSurface(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(segmentWidth)
                    .fillMaxHeight(),
                shape = CircleShape,
                role = GlassRole.Lens,
                haloScale = 0.8f,
                backdropOverride = backdropOverride,
            ) {}
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                options.forEachIndexed { index, label ->
                    val selected = index == selectedIndex
                    val textColor by animateColorAsState(
                        targetValue = if (selected) onGlassColor() else onGlassColor().copy(alpha = 0.55f),
                        animationSpec = tween(200),
                        label = "segmented-text",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable { onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = textColor,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    backdropOverride: com.kyant.backdrop.Backdrop? = null,
) {
    val env = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val ringAlpha by animateFloatAsState(
        targetValue = if (focused) 0.85f else 0f,
        animationSpec = tween(220),
        label = "search-ring",
    )
    GlassSurface(modifier = modifier.height(50.dp), shape = CircleShape, pressScale = 0.01f, haloScale = 0.7f, backdropOverride = backdropOverride) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(MeloIcons.Search, contentDescription = null, tint = onGlassColor(), modifier = Modifier.size(20.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = onGlassColor(), fontSize = 16.sp),
                cursorBrush = SolidColor(GlassTokens.accent),
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(placeholder, color = onGlassColor().copy(alpha = 0.5f), fontSize = 16.sp)
                    }
                    inner()
                },
            )
            AnimatedVisibility(
                visible = value.isNotEmpty(),
                enter = fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.6f),
                exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.6f),
            ) {
                Icon(
                    MeloIcons.Close, contentDescription = "清空", tint = onGlassColor().copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp).clickable { onValueChange("") },
                )
            }
        }
        if (ringAlpha > 0.01f) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight()
                    .border(1.5.dp, GlassTokens.accent.copy(alpha = ringAlpha), CircleShape),
            )
        }
    }
    if (env.reduceMotion) {
        // 减少动效时 ringAlpha 由 tween 驱动仍可接受（纯透明度），无需额外处理
    }
}

/**
 * 三页统一设置齿轮：主页/发现/资料库右上角悬浮固定（状态栏下 18dp、右边距 16dp、
 * 48dp 玻璃圆、23dp 图标），不随内容滑动；搜索页不放。调用方 align(TopEnd)。
 */
@Composable
fun FloatingSettingsGear(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdropOverride: com.kyant.backdrop.Backdrop? = null,
) {
    Box(modifier.padding(top = statusBarTopPadding() + 18.dp, end = 16.dp)) {
        GlassCircleButton(size = 48.dp, role = GlassRole.Shell, backdropOverride = backdropOverride, onClick = onClick) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(MeloIcons.Settings, "设置", tint = onGlassColor(), modifier = Modifier.size(23.dp))
            }
        }
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    tint: Color? = null,
    role: GlassRole = GlassRole.Card,
    sampling: GlassSampling = GlassSampling.Page, // 页内钮采样背景层，避免 scene 自采样成环
    backdropOverride: com.kyant.backdrop.Backdrop? = null,
) {
    GlassCircleButton(
        modifier = modifier, size = size, role = role, sampling = sampling,
        backdropOverride = backdropOverride, onClick = onClick,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, tint = tint ?: onGlassColor(), modifier = Modifier.size(iconSize))
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = (ms / 1000).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

val TabularFontFamily = FontFamily.Monospace

fun Float.toPercentInt(): Int = (this * 100).roundToInt()
