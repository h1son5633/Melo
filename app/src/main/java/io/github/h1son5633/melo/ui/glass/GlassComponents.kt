package io.github.h1son5633.melo.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.cardCorner),
    fillAlpha: Float = 1f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassSurface(modifier = modifier, shape = shape, fillAlpha = fillAlpha, blurRadius = GlassTokens.smallBlur, onClick = onClick, content = content)
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    size: Dp = 48.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    if (circular) {
        GlassCircleButton(modifier = modifier.size(size), onClick = onClick, content = content)
    } else {
        GlassSurface(modifier = modifier.height(48.dp), shape = CircleShape, fillAlpha = 1.15f, blurRadius = GlassTokens.smallBlur, haloScale = 0.7f, onClick = onClick) {
            Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
fun GlassSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)).clickable(onClick = onDismiss))
        GlassSurface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(GlassTokens.sheetCorner), fillAlpha = 1.2f, blurRadius = GlassTokens.sheetBlur) {
            Column(content = content)
        }
    }
}

@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)).clickable(onClick = onDismiss))
        GlassSurface(modifier = modifier.wrapContentSize(), shape = RoundedCornerShape(GlassTokens.sheetCorner), fillAlpha = 1.2f, blurRadius = GlassTokens.sheetBlur) {
            Column(content = content)
        }
    }
}

@Composable
fun GlassMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    if (!expanded) return
    Popup(onDismissRequest = onDismiss, alignment = Alignment.TopEnd) {
        GlassSurface(modifier = modifier.wrapContentSize(), shape = RoundedCornerShape(20.dp), fillAlpha = 1.2f, blurRadius = GlassTokens.sheetBlur) {
            Column {
                items.forEach { (label, action) ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { action() }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = onGlassColor(), modifier = Modifier.padding(0.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun GlassToast(message: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    GlassSurface(modifier = modifier, shape = CircleShape, fillAlpha = 1.25f, blurRadius = GlassTokens.navBlur, onClick = onClick) {
        Text(message, color = onGlassColor(), modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
    }
}

@Composable
fun GlassTopBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    GlassSurface(modifier = modifier.fillMaxWidth().height(96.dp), shape = RoundedCornerShape(GlassTokens.cardCorner), fillAlpha = 1.1f, blurRadius = GlassTokens.navBlur) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun GlassListRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    GlassSurface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), fillAlpha = 0.55f, blurRadius = GlassTokens.smallBlur, onClick = onClick) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/**
 * 松果菜单 morph 等效：菜单表面从源按钮尺寸（anchorSize）展开到目标尺寸，
 * 单一 progress 驱动宽高/圆角，spring 临界阻尼（开 stiffness 500、关 620），
 * 内容固定最终尺寸被裁切揭示、不淡入。关闭先 morph 收回再真正 dismiss，
 * 中途点按行直接执行并收回。采样 Chrome（Popup 独立窗口，采场景层）。
 */
@Composable
fun MorphGlassMenu(
    anchorSize: Dp,
    targetWidth: Dp,
    targetHeight: Dp,
    tint: Color? = null,
    backdropOverride: com.kyant.backdrop.Backdrop? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = androidx.compose.runtime.remember {
        androidx.compose.animation.core.Animatable(0f)
    }
    var closing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 500f),
        )
    }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(
                0f,
                androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 620f),
            )
            onDismiss()
        }
    }
    Popup(
        alignment = Alignment.TopEnd,
        offset = androidx.compose.ui.unit.IntOffset(
            0,
            with(androidx.compose.ui.platform.LocalDensity.current) { (anchorSize + 4.dp).roundToPx() },
        ),
        onDismissRequest = { close() },
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        val p = progress.value.coerceIn(0f, 1f)
        // 宽领先高稍滞后（松果 ReferenceCardMorph surfaceAt 的 shoulder 读法）
        val shoulder = p * (1f - p)
        val w = anchorSize + (targetWidth - anchorSize) * (p + 0.12f * shoulder).coerceIn(0f, 1f)
        val h = anchorSize + (targetHeight - anchorSize) * (p - 0.08f * shoulder).coerceIn(0f, 1f)
        GlassSurface(
            modifier = Modifier.size(width = w, height = h),
            shape = RoundedCornerShape(
                (anchorSize / 2) + (30.dp - anchorSize / 2) * p,
            ),
            role = GlassRole.Popover,
            sampling = GlassSampling.Chrome,
            backdropOverride = backdropOverride,
            tint = tint,
            haloScale = 0.8f,
        ) {
            // 内容按最终尺寸排版，表面生长裁切揭示；行点击由内容自行 close 后执行，
            // 这里把 close 经 CompositionLocal 暴露不便，改为内容点击先执行再由
            // 调用方状态变更卸载——为保留收回动画，内容应调用 MorphMenuClose.current
            androidx.compose.runtime.CompositionLocalProvider(
                LocalMorphMenuClose provides { close() },
            ) {
                Column(
                    Modifier.size(width = targetWidth, height = targetHeight)
                        .padding(8.dp),
                    content = content,
                )
            }
        }
    }
}

val LocalMorphMenuClose =
    androidx.compose.runtime.compositionLocalOf<() -> Unit> { {} }
