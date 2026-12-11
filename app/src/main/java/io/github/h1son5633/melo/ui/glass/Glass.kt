package io.github.h1son5633.melo.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

object GlassTokens {
    const val cornerSmoothing = 0.8f
    val cardCorner = 28.dp
    val sheetCorner = 32.dp
    val smallBlur = 20.dp
    val navBlur = 24.dp
    val sheetBlur = 40.dp
    const val lightFillAlpha = 0.34f
    const val lightNavAlpha = 0.50f
    const val darkFillAlpha = 0.10f
    const val darkOverlayAlpha = 0.18f
    const val highlightAlpha = 0.70f
    val onGlassLight = Color(0xFF1D2033)
    val onGlassDark = Color(0xFFFFFFFF)
    val shadowColor = Color(0xFF2A2A6E)
    val contactShadowOffset = 2.dp
    val contactShadowBlur = 4.dp
    const val contactShadowAlpha = 0.18f
    val floatingShadowOffset = 12.dp
    val floatingShadowBlur = 32.dp
    const val floatingShadowAlpha = 0.10f

    fun pressSpring() = spring<Float>(dampingRatio = 0.55f, stiffness = 900f)
    fun releaseSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow,
    )
}

data class GlassEnvironment(
    val dark: Boolean,
    val strength: Float = 0.7f,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
)

val LocalGlass = compositionLocalOf { GlassEnvironment(dark = false) }

@Composable
fun rememberGlassEnvironment(
    darkTheme: Boolean,
    strength: Float,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
): GlassEnvironment {
    val dark = when (darkTheme) { true -> true; false -> isSystemInDarkTheme() }
    return GlassEnvironment(dark, strength, reduceMotion, reduceTransparency)
}

@Composable
fun fillColor(alphaBoost: Float = 1f): Color {
    val env = LocalGlass.current
    val legacyBoost = if (android.os.Build.VERSION.SDK_INT < 31) 1.25f else 1f
    val base = if (env.reduceTransparency) {
        if (env.dark) Color(0xFF23233A) else Color(0xFFF2F2F7)
    } else if (env.dark) {
        Color.White.copy(alpha = (GlassTokens.darkFillAlpha * alphaBoost * legacyBoost).coerceIn(0f, 0.32f))
    } else {
        Color.White.copy(alpha = ((GlassTokens.lightFillAlpha + env.strength * 0.1f) * alphaBoost * legacyBoost).coerceIn(0f, 0.68f))
    }
    return base
}

@Composable
fun onGlassColor(): Color {
    val env = LocalGlass.current
    return if (env.dark) GlassTokens.onGlassDark else GlassTokens.onGlassLight
}

@Composable
fun MeloBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val env = LocalGlass.current
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "bg-drift")
    val drift by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(48_000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "drift",
    )
    val colors = if (env.dark) {
        listOf(Color(0xFF0E1230), Color(0xFF2A1B4D), Color(0xFF3A2430))
    } else {
        listOf(Color(0xFFBFD9FF), Color(0xFFE3C9FF), Color(0xFFFFDCC2))
    }
    val blobAlpha = if (env.dark) 0.22f else 0.35f
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(1200f, 1600f))),
    ) {
        val blobs = listOf(Color(0xFF8FB8FF), Color(0xFFD9A7FF), Color(0xFFFFC9A3))
        blobs.forEachIndexed { index, color ->
            val dx = sin((drift * 6.28f) + index * 2.1f) * 40f
            val dy = sin((drift * 6.28f) + index * 1.3f + 1f) * 30f
            Box(
                modifier = Modifier
                    .offset(x = (index * 120).dp + dx.dp, y = (index * 180 + 40).dp + dy.dp)
                    .fillMaxSize(0.7f)
                    .blur(120.dp)
                    .background(Brush.radialGradient(listOf(color.copy(alpha = blobAlpha), Color.Transparent)), CircleShape),
            )
        }
        content()
    }
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.cardCorner),
    fillAlpha: Float = 1f,
    blurRadius: Dp = GlassTokens.smallBlur,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val env = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val targetScale = if (pressed && onClick != null) 0.96f else 1f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (env.reduceMotion) androidx.compose.animation.core.snap()
        else if (pressed) GlassTokens.pressSpring() else GlassTokens.releaseSpring(),
        label = "glass-press",
    )
    val fill = fillColor(fillAlpha)
    val highlight = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (env.dark) 0.35f else GlassTokens.highlightAlpha),
            Color.White.copy(alpha = 0f),
            Color.Black.copy(alpha = 0.06f),
        ),
    )
    var base = modifier
        .scale(scale)
        .shadow(
            elevation = GlassTokens.contactShadowOffset, shape = shape, clip = false,
            ambientColor = GlassTokens.shadowColor.copy(alpha = GlassTokens.contactShadowAlpha),
            spotColor = GlassTokens.shadowColor.copy(alpha = GlassTokens.contactShadowAlpha),
        )
        .shadow(
            elevation = GlassTokens.floatingShadowOffset, shape = shape, clip = false,
            ambientColor = GlassTokens.shadowColor.copy(alpha = GlassTokens.floatingShadowAlpha),
            spotColor = GlassTokens.shadowColor.copy(alpha = GlassTokens.floatingShadowAlpha),
        )
        .clip(shape)
        .background(fill)
    base = base.border(1.dp, highlight, shape)
    if (onClick != null) base = base.clickable(interactionSource = interaction, indication = null, onClick = onClick)
    Box(modifier = base, content = content)
}

@Composable
fun GlassCircleButton(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassSurface(modifier = modifier.size(size), shape = CircleShape, onClick = onClick, content = content)
}
