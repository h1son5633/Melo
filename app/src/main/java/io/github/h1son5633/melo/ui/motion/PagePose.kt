package io.github.h1son5633.melo.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * 松果 PlayerCoverMotion.playerPagePose 移植：整页以封面为锚的均匀变换。
 * 单一 progress 0..1：0 时页内封面恰落在源（迷你条/歌单卡）bounds，
 * 1 时整页原位。文字、控件、背景都在页内一起缩放，不单独飞封面。
 */
data class PagePose(val scale: Float, val translation: Offset)

fun pagePose(source: Rect, target: Rect, progress: Float): PagePose? {
    if (!source.isValid() || !target.isValid() || !progress.isFinite()) return null
    val startScale = source.width / target.width
    val p = progress.coerceIn(0f, 1f)
    val scale = startScale + (1f - startScale) * p
    val left = source.left + (target.left - source.left) * p
    val top = source.top + (target.top - source.top) * p
    return PagePose(scale, Offset(left - target.left * scale, top - target.top * scale))
}

private fun Rect.isValid(): Boolean =
    width > 1f && height > 1f && left.isFinite() && top.isFinite() &&
        right.isFinite() && bottom.isFinite()

/**
 * 整页 pose 应用：TransformOrigin(0,0) + scale/translation，圆角随 progress
 * 从源卡圆角收到 0（松果 screenCorners 等效）。progress 以 lambda 传入，
 * 只在 graphicsLayer 阶段读取，动画不触发整页重组。
 */
fun Modifier.pagePoseLayer(
    source: Rect?,
    target: Rect?,
    sourceRadiusDp: Float,
    progress: () -> Float,
): Modifier = graphicsLayer {
    val p = progress().coerceIn(0f, 1f)
    val pose = if (source != null && target != null) pagePose(source, target, p) else null
    if (pose != null && p < 0.999f) {
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = pose.scale
        scaleY = pose.scale
        translationX = pose.translation.x
        translationY = pose.translation.y
        shape = RoundedCornerShape((sourceRadiusDp * (1f - p)).dp)
        clip = true
        // 不淡出：整页实心缩到源卡尺寸与源卡重合，文字不先消失
    }
}
