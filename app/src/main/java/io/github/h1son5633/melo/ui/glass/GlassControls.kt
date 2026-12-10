package io.github.h1son5633.melo.ui.glass

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** 玻璃开关（参数与手感参考松果 GlassSwitch：胶囊轨道 + 玻璃圆钮）。 */
@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val env = LocalGlass.current
    val knobOffset by animateDpAsState(if (checked) 22.dp else 2.dp, label = "switch-knob")
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(CircleShape)
            .background(if (checked) Color(0xFF007AFF).copy(alpha = 0.55f) else fillColor())
            .border(1.dp, Color.White.copy(alpha = if (env.dark) 0.25f else 0.6f), CircleShape)
            .clickable { onCheckedChange(!checked) },
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset, y = 2.dp)
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.9f)),
        )
    }
}

/** 玻璃滑块：拖动时轨道变粗（规格 §4.3 进度条同款行为）。 */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    var fraction by remember(value) { mutableFloatStateOf(
        ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f),
    ) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + fraction * (valueRange.endInclusive - valueRange.start))
                    },
                    onHorizontalDrag = { change, _ ->
                        fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + fraction * (valueRange.endInclusive - valueRange.start))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.30f)),
        )
        Box(
            modifier = Modifier.fillMaxWidth(fraction).height(6.dp).clip(CircleShape)
                .background(onGlassColor().copy(alpha = 0.85f)),
        )
        Box(
            modifier = Modifier.fillMaxWidth(fraction),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White)
                .border(1.dp, Color.Black.copy(alpha = 0.08f), CircleShape))
        }
    }
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier = modifier.height(36.dp),
        shape = CircleShape,
        fillAlpha = if (selected) 1.4f else 0.8f,
        onClick = onClick,
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(
                text, color = onGlassColor(),
                fontSize = 14.sp,
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
            )
        }
    }
}

@Composable
fun GlassSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(modifier = modifier.height(40.dp), shape = CircleShape) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color.White.copy(alpha = 0.55f) else Color.Transparent)
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = onGlassColor(), fontSize = 13.sp)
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
) {
    GlassSurface(modifier = modifier.height(48.dp), shape = CircleShape) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(MeloIcons.Search, contentDescription = null, tint = onGlassColor(), modifier = Modifier.size(20.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = onGlassColor(), fontSize = 16.sp),
                cursorBrush = SolidColor(onGlassColor()),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(placeholder, color = onGlassColor().copy(alpha = 0.5f), fontSize = 16.sp)
                    }
                    inner()
                },
            )
            if (value.isNotEmpty()) {
                Icon(
                    MeloIcons.Close, contentDescription = "清空", tint = onGlassColor(),
                    modifier = Modifier.size(18.dp).clickable { onValueChange("") },
                )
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
    size: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 22.dp,
    tint: Color? = null,
) {
    GlassCircleButton(modifier = modifier, size = size, onClick = onClick) {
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
