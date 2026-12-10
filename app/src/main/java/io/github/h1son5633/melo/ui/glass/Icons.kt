package io.github.h1son5633.melo.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** 把 PathParser 的节点逐个落到 PathBuilder 上（新版 Compose 已无 addPathNodes，自己映射）。 */
private fun PathBuilder.applyNodes(nodes: List<PathNode>) {
    for (n in nodes) {
        when (n) {
            is PathNode.MoveTo -> moveTo(n.x, n.y)
            is PathNode.RelativeMoveTo -> moveToRelative(n.dx, n.dy)
            is PathNode.LineTo -> lineTo(n.x, n.y)
            is PathNode.RelativeLineTo -> lineToRelative(n.dx, n.dy)
            is PathNode.HorizontalTo -> horizontalLineTo(n.x)
            is PathNode.RelativeHorizontalTo -> horizontalLineToRelative(n.dx)
            is PathNode.VerticalTo -> verticalLineTo(n.y)
            is PathNode.RelativeVerticalTo -> verticalLineToRelative(n.dy)
            is PathNode.QuadTo -> quadTo(n.x1, n.y1, n.x2, n.y2)
            is PathNode.RelativeQuadTo -> quadToRelative(n.dx1, n.dy1, n.dx2, n.dy2)
            is PathNode.ReflectiveQuadTo -> reflectiveQuadTo(n.x, n.y)
            is PathNode.RelativeReflectiveQuadTo -> reflectiveQuadToRelative(n.dx, n.dy)
            is PathNode.CurveTo -> curveTo(n.x1, n.y1, n.x2, n.y2, n.x3, n.y3)
            is PathNode.RelativeCurveTo -> curveToRelative(n.dx1, n.dy1, n.dx2, n.dy2, n.dx3, n.dy3)
            is PathNode.ReflectiveCurveTo -> reflectiveCurveTo(n.x1, n.y1)
            is PathNode.RelativeReflectiveCurveTo -> reflectiveCurveToRelative(n.dx1, n.dy1)
            is PathNode.ArcTo -> arcTo(n.horizontalEllipseRadius, n.verticalEllipseRadius, n.theta, n.isMoreThanHalf, n.isPositiveArc, n.x1, n.y1)
            is PathNode.RelativeArcTo -> arcToRelative(n.horizontalEllipseRadius, n.verticalEllipseRadius, n.theta, n.isMoreThanHalf, n.isPositiveArc, n.dx1, n.dy1)
            is PathNode.Close -> close()
        }
    }
}

/** 自绘细线图标（规格 §3.1：描边 1.75、圆角端点，不引入 material-icons-extended）。 */
private fun lineIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    ).apply(block).build()

private fun ImageVector.Builder.strokePath(data: String) {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.75f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathFillType = PathFillType.NonZero,
    ) { applyNodes(PathParser().parsePathString(data).toNodes()) }
}

private fun ImageVector.Builder.fillPath(data: String) {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.NonZero,
    ) { applyNodes(PathParser().parsePathString(data).toNodes()) }
}

object MeloIcons {
    val Home = lineIcon("home") { strokePath("M4 11 L12 4 L20 11 M6 9.5 V20 H18 V9.5") }
    val Library = lineIcon("library") { strokePath("M5 4 V20 M9 4 V20 M9 8 L19 5.5 L16.5 19.5 L9.8 17.8") }
    val Settings = lineIcon("settings") {
        strokePath("M12 9 a3 3 0 1 0 0.01 0 M12 3 v3 M12 18 v3 M3 12 h3 M18 12 h3 M5.6 5.6 l2.1 2.1 M16.3 16.3 l2.1 2.1 M18.4 5.6 l-2.1 2.1 M7.7 16.3 l-2.1 2.1")
    }
    val Search = lineIcon("search") { strokePath("M11 5 a6 6 0 1 0 0.01 0 M15.5 15.5 L21 21") }
    val Play = lineIcon("play") { fillPath("M8 5.5 L19 12 L8 18.5 Z") }
    val Pause = lineIcon("pause") { fillPath("M7 5 h3.5 v14 H7 Z M13.5 5 H17 v14 h-3.5 Z") }
    val Next = lineIcon("next") { fillPath("M6 5.5 L16 12 L6 18.5 Z M17.5 5 h2 v14 h-2 Z") }
    val Previous = lineIcon("previous") { fillPath("M18 5.5 L8 12 L18 18.5 Z M4.5 5 h2 v14 h-2 Z") }
    val Heart = lineIcon("heart") {
        strokePath("M12 20 C6 16 3.5 12.8 3.5 9.6 C3.5 6.9 5.6 5 8 5 C9.6 5 11.1 5.8 12 7 C12.9 5.8 14.4 5 16 5 C18.4 5 20.5 6.9 20.5 9.6 C20.5 12.8 18 16 12 20 Z")
    }
    val HeartFilled = lineIcon("heart-filled") {
        fillPath("M12 20 C6 16 3.5 12.8 3.5 9.6 C3.5 6.9 5.6 5 8 5 C9.6 5 11.1 5.8 12 7 C12.9 5.8 14.4 5 16 5 C18.4 5 20.5 6.9 20.5 9.6 C20.5 12.8 18 16 12 20 Z")
    }
    val List = lineIcon("list") { strokePath("M8 6 h12 M8 12 h12 M8 18 h12 M4 6 h0.5 M4 12 h0.5 M4 18 h0.5") }
    val Close = lineIcon("close") { strokePath("M6 6 L18 18 M18 6 L6 18") }
    val More = lineIcon("more") { fillPath("M5 10.8 a1.4 1.4 0 1 0 0.01 0 M12 10.8 a1.4 1.4 0 1 0 0.01 0 M19 10.8 a1.4 1.4 0 1 0 0.01 0") }
    val Music = lineIcon("music") { strokePath("M9 18.5 V6 L20 4 V16.5 M9 18.5 a3 3 0 1 0 0.01 0 M20 16.5 a3 3 0 1 0 0.01 0") }
    val Lyrics = lineIcon("lyrics") { strokePath("M5 5 h14 M5 10 h14 M5 15 h9 M5 20 h12") }
    val Shuffle = lineIcon("shuffle") { strokePath("M4 6 h4 l8 12 h4 M20 6 h-4 l-2.5 3.8 M4 18 h4 l2.5 -3.8 M17 3.5 L20 6 L17 8.5 M17 15.5 L20 18 L17 20.5") }
    val Repeat = lineIcon("repeat") { strokePath("M4 9 a8 6 0 0 1 14 -2 M20 15 a8 6 0 0 1 -14 2 M18 3.5 V7 H14.5 M6 20.5 V17 H9.5") }
    val RepeatOne = lineIcon("repeat-one") { strokePath("M4 9 a8 6 0 0 1 14 -2 M20 15 a8 6 0 0 1 -14 2 M18 3.5 V7 H14.5 M6 20.5 V17 H9.5 M12 9.5 V15 M10.8 11 L12 9.8") }
    val Moon = lineIcon("moon") { strokePath("M20 14.5 A8.5 8.5 0 1 1 9.5 4 A7 7 0 0 0 20 14.5 Z") }
    val Quality = lineIcon("quality") { strokePath("M5 10 v4 M9.5 7 v10 M14 4.5 v15 M18.5 9 v6") }
    val User = lineIcon("user") { strokePath("M12 11 a4 4 0 1 0 0.01 0 M4.5 20.5 C6 16.5 9 15 12 15 C15 15 18 16.5 19.5 20.5") }
    val Check = lineIcon("check") { strokePath("M5 12.5 L10 17.5 L19 7") }
    val ChevronDown = lineIcon("chevron-down") { strokePath("M5 9 L12 16 L19 9") }
    val Trash = lineIcon("trash") { strokePath("M5 7 h14 M10 7 V4.5 H14 V7 M7 7 l1 13.5 H16 L17 7 M10.5 11 v6 M13.5 11 v6") }
}
