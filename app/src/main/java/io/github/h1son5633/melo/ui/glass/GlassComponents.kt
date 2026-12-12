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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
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
        GlassSurface(modifier = modifier.height(48.dp), shape = CircleShape, fillAlpha = 1.15f, blurRadius = GlassTokens.smallBlur, haloScale = 0.3f, onClick = onClick) {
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
