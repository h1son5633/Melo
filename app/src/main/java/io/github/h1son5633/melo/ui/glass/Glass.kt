package io.github.h1son5633.melo.ui.glass

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 无 ripple indication（MusicOne 同款）：按压反馈只靠缩放/厚度动画，不画方形水波纹。 */
object NoRippleIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

/**
 * 磨砂玻璃令牌（规格 §3.1）。光学数值综合松果 chrome 实测配方
 * （SongChromeReferenceMaterial 的 OpticalRecipe：壳 blur 3.5dp/bevel 11dp/
 * refraction 18dp，透镜 blur 0.45dp/bevel 7dp/refraction 5dp，弹层 blur 8dp）
 * 与 MusicOne 胶囊的白雾可读性（浅色白 α0.55、blur 20dp）：Melo 背景是彩色
 * 渐变，纯清玻璃压不住文字，所以壳层 blur 提到 16dp 并铺白雾 wash，
 * 折射与高光仍按松果数值走。
 */
object GlassTokens {
    const val cornerSmoothing = 0.8125f
    val cardCorner = 28.dp
    val sheetCorner = 32.dp
    val smallBlur = 14.dp
    val navBlur = 16.dp
    val sheetBlur = 24.dp
    const val lightFillAlpha = 0.34f
    const val lightNavAlpha = 0.42f
    const val darkFillAlpha = 0.16f
    const val darkOverlayAlpha = 0.18f
    const val highlightAlpha = 0.32f
    val onGlassLight = Color(0xFF1D2033)
    val onGlassDark = Color(0xFFFFFFFF)
    val accent = Color(0xFF0A84FF)
    val shadowColor = Color(0xFF2A2A6E)

    /** 按下弹簧：规格 response 0.24s / bounce 0.2 换算并保留可见回弹。 */
    fun pressSpring() = spring<Float>(dampingRatio = 0.72f, stiffness = 650f)

    /** 松手弹簧：规格 response 0.5s / bounce 0.42 换算。 */
    fun releaseSpring() = spring<Float>(dampingRatio = 0.62f, stiffness = 380f)

    /** 页面/弹层通用弹簧。 */
    fun motionSpring() = spring<Float>(dampingRatio = 0.86f, stiffness = 320f)
}

enum class GlassRole { Shell, Lens, Popover, Card, ContentCard }

/**
 * 玻璃采样语义，与 [GlassRole]（光学配方）完全解耦——role 只决定 blur/bevel/
 * refraction/wash，绝不决定采样哪一层。
 *
 * 铁律（v0.2.1/v0.2.3 启动卡退两次同因）：采样源必须是玻璃的兄弟、不能是祖先。
 * - [Page]（默认）：玻璃位于 sceneBackdrop 的 layerBackdrop 层内部（各页面、
 *   设置页、歌单页内的一切玻璃，包括 Shell/Popover 角色），只采样背景层
 *   bgBackdrop。页内玻璃若采样 sceneBackdrop，等于把包含自身的层画回自己，
 *   首帧图形管线成环卡死。
 * - [Chrome]：玻璃位于 sceneBackdrop 层外（底栏胶囊/迷你播放器/账号圆/
 *   消息条/登录弹层）或独立 Popup 窗口（歌单菜单）时才显式传，采样
 *   sceneBackdrop（背景+页面内容）。
 */
enum class GlassSampling { Page, Chrome }

private data class GlassRecipe(
    val blurDp: Float,
    val bevelDp: Float,
    val refractionDp: Float,
    val washLight: Float,
    val washDark: Float,
)

// 完全松果数值（用户定版「完全是松果的玻璃」），逐项出处：
// Shell/Lens/Popover = SongChromeReferenceMaterial.kt SharedShellOptics /
// SelectionOptics / PopoverOptics（diffusion/bevel/refraction/lightWash/darkWash
// 原样）；Card = LiquidGlassMaterial.kt LiquidGlassMaterialOptics
// （FloatingBlurDp 6 / EdgeDp 16 / RefractionDp 8）+ 壳 wash。
// 无外阴影 shadow=null、highlight 1.2dp/0.65dp/Ambient 0.40·0.48、
// 表面密度黑 0.035/白 0.010，均同 SongChromeReferenceMaterial。
private fun recipe(role: GlassRole): GlassRecipe = when (role) {
    GlassRole.Shell -> GlassRecipe(3.5f, 11f, 18f, 0.035f, 0.05f)
    GlassRole.Lens -> GlassRecipe(0.45f, 7f, 5f, 0.005f, 0.012f)
    GlassRole.Popover -> GlassRecipe(8f, 12f, 18f, 0.07f, 0.08f)
    GlassRole.Card -> GlassRecipe(6f, 16f, 8f, 0.035f, 0.05f)
    // 内容卡（松果 L1 CONTENT / UiLayerSpec ContentCardRadius 24）：光学同 Card
    // （blur 6 / edge 16 / refraction 8），wash 加强到可见程度——背景本身已重模糊
    // +明暗罩，壳 wash 量级在内容卡上根本看不出玻璃。无黑圈阴影。
    GlassRole.ContentCard -> GlassRecipe(6f, 16f, 8f, 0.16f, 0.14f)
}

data class GlassEnvironment(
    val dark: Boolean,
    val strength: Float = 0.7f,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    /** 背景渐变采样层（bgBackdrop），[GlassSampling.Page] 用。 */
    val backdrop: Backdrop? = null,
    /** 背景+页面内容采样层（sceneBackdrop），仅 [GlassSampling.Chrome] 用。 */
    val chromeBackdrop: Backdrop? = null,
)

val LocalGlass = compositionLocalOf { GlassEnvironment(dark = false) }

/** 状态栏高度：沉浸式页面列表全屏铺满，顶部距离走 contentPadding，内容可滑进状态栏区域。 */
@Composable
fun statusBarTopPadding(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@Composable
fun fillColor(alphaBoost: Float = 1f): Color {
    val env = LocalGlass.current
    return if (env.reduceTransparency) {
        if (env.dark) Color(0xFF23233A) else Color(0xFFF2F2F7)
    } else if (env.dark) {
        Color(0xFF1A1C2E).copy(alpha = (GlassTokens.darkFillAlpha + 0.22f) * alphaBoost)
    } else {
        Color.White.copy(alpha = (GlassTokens.lightFillAlpha + env.strength * 0.12f) * alphaBoost)
    }
}

@Composable
fun onGlassColor(): Color {
    val env = LocalGlass.current
    return if (env.dark) GlassTokens.onGlassDark else GlassTokens.onGlassLight
}

@Composable
fun secondaryGlassColor(): Color = onGlassColor().copy(alpha = 0.60f)

/**
 * 松果 glassOutlineShadow 移植（GlassOpticsAndBackdrop.kt:250-276）：
 * 透明玻璃不能用 elevation 阴影（会在内部留矩形块），用三层轮廓描边
 * 只画 rim 外侧。加在 drawBackdrop 之外，父容器不要 clip 外扩部分。
 */
fun Modifier.glassOutlineShadow(shape: Shape, strength: () -> Float = { 1f }): Modifier =
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val interior = Path().apply {
            when (outline) {
                is Outline.Rectangle -> addRect(outline.rect)
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        val layers = listOf(14f to 0.018f, 9f to 0.025f, 4f to 0.035f).map { (width, alpha) ->
            Stroke(width.dp.toPx()) to alpha
        }
        onDrawBehind {
            val opacity = strength().coerceIn(0f, 1f)
            if (opacity > 0f) clipPath(interior, ClipOp.Difference) {
                translate(0f, 2.dp.toPx()) {
                    layers.forEach { (stroke, alpha) ->
                        drawOutline(outline, Color.Black.copy(alpha = alpha * opacity), style = stroke)
                    }
                }
            }
        }
    }

/**
 * 真玻璃修饰符：Kyant drawBackdrop 实时采样（vibrancy → blur → lens 折射），
 * 参数来自松果 OpticalRecipe。API 26–30 或减少透明度时降级为高不透明乳白
 * （规格 §3.5，实心色借松果 Efficient 档 #F4F4F4/#282828）。
 * [thickness] 以 lambda 传入、只在 effects/draw 阶段读取，按下加深不触发重组。
 */
@Composable
fun Modifier.meloGlass(
    shape: Shape,
    role: GlassRole = GlassRole.Card,
    sampling: GlassSampling = GlassSampling.Page,
    backdropOverride: Backdrop? = null,
    thickness: () -> Float = { 1f },
    washScale: Float = 1f,
    tint: Color? = null,
    haloScale: Float = 1f,
    // 轮廓黑圈默认关（松果 SharedGlassSurfacePolicy darkOutline=0）；
    // 仅播放类浮层按松果 unifiedPlaybackGlassShadow 传 0.12。
    // 与 haloScale（lens/highlight 缩放）拆开，互不影响。
    outlineStrength: Float = 0f,
): Modifier {
    val env = LocalGlass.current
    // 采样只由 sampling 决定，不看 role。Page 绝不回退到 chromeBackdrop：
    // 背景层缺失时宁可走下方实心降级，也不能让页内玻璃采样包含自身的场景层。
    val backdrop = backdropOverride ?: when (sampling) {
        GlassSampling.Page -> env.backdrop
        GlassSampling.Chrome -> env.chromeBackdrop ?: env.backdrop
    }
    if (env.reduceTransparency || Build.VERSION.SDK_INT < 31 || backdrop == null) {
        val fill = if (env.reduceTransparency) {
            if (env.dark) Color(0xFF23233A) else Color(0xFFF2F2F7)
        } else if (env.dark) {
            Color(0xFF282828).copy(alpha = 0.86f)
        } else {
            Color(0xFFF4F4F4).copy(alpha = 0.86f)
        }
        val highlight = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (env.dark) 0.35f else GlassTokens.highlightAlpha),
                Color.White.copy(alpha = 0f),
                Color.White.copy(alpha = 0f),
            ),
        )
        return this
            .glassOutlineShadow(shape, strength = { outlineStrength })
            .clip(shape)
            .background(fill)
            .border(1.dp, highlight, shape)
    }
    val r = recipe(role)
    val blurDp = r.blurDp
    val wash = (if (env.dark) r.washDark else r.washLight) * washScale
    val dark = env.dark
    return this
        .glassOutlineShadow(shape, strength = { outlineStrength })
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                val t = thickness().coerceIn(0f, 1.8f)
                vibrancy()
                blur((blurDp * if (t == 0f) 0f else 1f).dp.toPx())
                if (Build.VERSION.SDK_INT >= 33) {
                    lens((r.bevelDp * haloScale * t).dp.toPx(), (r.refractionDp * haloScale * t).dp.toPx())
                }
            },
            // 松果 Lens：rimStrength=0 且 Ambient 高光只给非 Lens 兜底；
            // 给透镜加环境 rim 会读成凹坑边缘，故 Lens 不画 highlight，
            // 凸起感由下方 dome 渐变 + 外侧投影（outlineShadow）给。
            highlight = if (role == GlassRole.Lens) null else {
                {
                Highlight(
                    width = 1.2.dp,
                    blurRadius = 0.65.dp,
                    style = HighlightStyle.Ambient(
                        intensity = (if (dark) 0.48f else 0.40f) * haloScale,
                    ),
                ).copy(alpha = (thickness().coerceIn(0f, 1.8f) * 0.85f).coerceAtMost(1f))
                }
            },
            shadow = null,
            onDrawSurface = {
                // 松果 wash：向中性色混合（浅→白/深→黑），alpha 原样
                val base = if (dark) Color.Black else Color.White
                drawRect(base.copy(alpha = wash.coerceIn(0f, 0.16f)))
                // 表面密度（SongChromeReferenceMaterial onDrawSurface 原样）
                if (role != GlassRole.Lens) {
                    drawRect(
                        if (dark) Color.White.copy(alpha = 0.010f)
                        else Color.Black.copy(alpha = 0.035f),
                    )
                }
                if (role == GlassRole.Lens) {
                    // 凸透镜包裹：上半 dome 高光、下缘轻压暗，中心透亮（松果 magnification 0.022 的凸起读法）
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.14f else 0.20f),
                                Color.White.copy(alpha = 0f),
                                Color.Black.copy(alpha = if (dark) 0.02f else 0.045f),
                            ),
                        ),
                    )
                }
                if (role == GlassRole.ContentCard) {
                    // 顶部边缘高光渐变 + 顶边亮线：卡底/信息区玻璃感明确，封面图在内容层不糊
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.10f else 0.16f),
                                Color.White.copy(alpha = 0f),
                            ),
                            startY = 0f,
                            endY = size.height * 0.45f,
                        ),
                    )
                    drawLine(
                        Color.White.copy(alpha = if (dark) 0.28f else 0.45f),
                        start = Offset(0f, 0.75f),
                        end = Offset(size.width, 0.75f),
                        strokeWidth = 1.5f,
                    )
                }
                if (tint != null) drawRect(tint.copy(alpha = 0.08f))
            },
        )
}

/**
 * 背景层（松果 CoverAmbient 等效）：什么音乐就是什么背景——
 * 当前歌曲封面放大重模糊铺底 + 明暗罩，玻璃采样本层透出封面氛围；
 * 无歌曲时中性兜底。静态图不漂移，避免 backdrop 每帧失效。
 */
@Composable
fun MeloBackgroundArt(modifier: Modifier = Modifier, artworkUrl: String? = null) {
    val env = LocalGlass.current
    val fallback = if (env.dark) {
        listOf(Color(0xFF14161F), Color(0xFF1D2033))
    } else {
        listOf(Color(0xFFF2F3F7), Color(0xFFE8EAF2))
    }
    Box(
        modifier = modifier.fillMaxSize()
            .background(Brush.linearGradient(fallback, start = Offset.Zero, end = Offset(1200f, 1600f))),
    ) {
        if (artworkUrl != null) {
            AsyncImage(
                model = artworkUrl.replaceFirst("http://", "https://"),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }
                    .blur(64.dp),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            if (env.dark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.38f),
                            if (env.dark) Color.Black.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.52f),
                        ),
                    ),
                ),
            )
        }
    }
}

/** 兼容旧调用：背景 + 内容。 */
@Composable
fun MeloBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize()) {
        MeloBackgroundArt()
        content()
    }
}

/**
 * 玻璃表面：真 backdrop 模糊+折射（API 31+），按下鼓起放大（松果方向）
 * + 光学厚度加深，松手弹簧回弹。所有可点玻璃统一走这里。
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.cardCorner),
    role: GlassRole = GlassRole.Card,
    sampling: GlassSampling = GlassSampling.Page,
    fillAlpha: Float = 1f,
    blurRadius: Dp = GlassTokens.smallBlur,
    backdropOverride: Backdrop? = null,
    pressScale: Float = 0.035f,
    tint: Color? = null,
    haloScale: Float = 1f,
    outlineStrength: Float = 0f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val env = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        if (onClick == null) return@LaunchedEffect
        if (env.reduceMotion) {
            press.snapTo(if (pressed) 1f else 0f)
        } else {
            press.animateTo(
                if (pressed) 1f else 0f,
                if (pressed) GlassTokens.pressSpring() else GlassTokens.releaseSpring(),
            )
        }
    }
    var base = modifier
        .graphicsLayer {
            val s = 1f + pressScale * press.value
            scaleX = s
            scaleY = s
        }
        .meloGlass(
            shape = shape,
            role = role,
            sampling = sampling,
            backdropOverride = backdropOverride,
            thickness = { 1f + 0.45f * press.value },
            washScale = fillAlpha,
            tint = tint,
            haloScale = haloScale,
            outlineStrength = outlineStrength,
        )
    if (onClick != null) {
        base = base.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    }
    Box(modifier = base, content = content)
}

@Composable
fun GlassCircleButton(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    role: GlassRole = GlassRole.Card,
    // 默认 Page（采样背景层）：页内按钮位于 sceneBackdrop 层内部，
    // 采样 scene 会自采样成环（v0.2.1/v0.2.3 启动卡退主因）。
    // 层外浮层钮（如底栏账号圆）才显式传 Chrome。
    sampling: GlassSampling = GlassSampling.Page,
    backdropOverride: Backdrop? = null,
    tint: Color? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier.size(size),
        shape = CircleShape,
        role = role,
        sampling = sampling,
        backdropOverride = backdropOverride,
        tint = tint,
        haloScale = 0.7f,
        pressScale = 0.07f,
        onClick = onClick,
        content = content,
    )
}

private val entranceSeen = mutableSetOf<Any>()

/**
 * 列表/卡片入场：淡入 + 上移 16dp，弹簧落位，按 index 交错延迟。
 * 动画值在 graphicsLayer 阶段读取；减少动效时直接到位。
 */
@Composable
fun Modifier.entrance(index: Int = 0, key: Any? = null): Modifier {
    val env = LocalGlass.current
    // 已入场过的 key 不重播：列表快速滑动 item 复用时不再闪现/拖影
    val seen = remember(key) { key != null && key in entranceSeen }
    val progress = remember(key) { Animatable(if (env.reduceMotion || seen) 1f else 0f) }
    LaunchedEffect(key) {
        if (key != null) { if (entranceSeen.size > 500) entranceSeen.clear(); entranceSeen.add(key) }
        if (env.reduceMotion || seen) {
            progress.snapTo(1f)
        } else if (progress.value < 1f) {
            delay((index.coerceIn(0, 10) * 45).toLong())
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 300f))
        }
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 16.dp.toPx()
        val s = 0.97f + 0.03f * p
        scaleX = s
        scaleY = s
    }
}

/** 横滑行贴边：抵消页面 16dp 外边距向左右展开，首项靠 contentPadding 与标题对齐，滚动时卡片可贴到屏幕边缘。 */
fun Modifier.horizontalBleed(pagePadding: Dp = 16.dp): Modifier = this.layout { measurable, constraints ->
    val extra = (pagePadding * 2).roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth + extra),
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-pagePadding.roundToPx(), 0)
    }
}

/** 按压脉冲（MusicOne PlaybackControlButton）：点击后 snap 到 1 再衰减。 */
@Composable
fun rememberPressPulse(): Pair<Animatable<Float, *>, () -> Unit> {
    val env = LocalGlass.current
    val pulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val trigger: () -> Unit = {
        if (!env.reduceMotion) {
            scope.launch {
                pulse.snapTo(1f)
                pulse.animateTo(
                    0f,
                    tween(280, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)),
                )
            }
        }
    }
    return pulse to trigger
}

@Composable
fun animateGlassFloat(target: Float, label: String): Float {
    val env = LocalGlass.current
    val value by animateFloatAsState(
        targetValue = target,
        animationSpec = if (env.reduceMotion) snap() else GlassTokens.motionSpring(),
        label = label,
    )
    return value
}
