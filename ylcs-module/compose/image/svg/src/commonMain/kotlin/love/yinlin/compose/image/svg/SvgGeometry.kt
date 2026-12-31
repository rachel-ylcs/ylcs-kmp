package love.yinlin.compose.image.svg

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import love.yinlin.foundation.parser.svg.*

internal class SvgGeometry(val width: Double, val height: Double) {
    fun x(length: SvgLength): Double = resolve(length, width)
    fun y(length: SvgLength): Double = resolve(length, height)
    fun radius(length: SvgLength): Double = resolve(length, kotlin.math.hypot(width, height) / kotlin.math.sqrt(2.0))

    fun path(element: SvgElement): Path? = when (element) {
        is SvgPath -> PathParser().addPathNodes(element.commands.map { it.pathNode() }).toPath()
        is SvgRect -> {
            val left = x(element.x)
            val top = y(element.y)
            val w = x(element.width)
            val h = y(element.height)
            if (w <= 0 || h <= 0) null
            else {
                val rect = svgRect(left, top, w, h)
                val rx = element.rx ?: element.ry
                val ry = element.ry ?: element.rx
                Path().apply {
                    if (rx == null || ry == null || rx.value == 0.0 || ry.value == 0.0) addRect(rect)
                    else addRoundRect(RoundRect(rect, CornerRadius(minOf(x(rx), w / 2).svgFloat(), minOf(y(ry), h / 2).svgFloat())))
                }
            }
        }
        is SvgCircle -> oval(x(element.cx), y(element.cy), radius(element.r), radius(element.r))
        is SvgEllipse -> oval(x(element.cx), y(element.cy), x(element.rx), y(element.ry))
        is SvgLine -> Path().apply {
            moveTo(x(element.x1).svgFloat(), y(element.y1).svgFloat())
            lineTo(x(element.x2).svgFloat(), y(element.y2).svgFloat())
        }
        is SvgPolyline -> polygon(element.points, false)
        is SvgPolygon -> polygon(element.points, true)
        else -> null
    }

    private fun oval(x: Double, y: Double, rx: Double, ry: Double): Path? =
        if (rx <= 0 || ry <= 0) null else Path().apply { addOval(svgRect(x - rx, y - ry, rx * 2, ry * 2)) }

    private fun polygon(points: List<SvgPoint>, closed: Boolean): Path? {
        if (points.isEmpty()) return null
        return Path().apply {
            moveTo(points[0].x.svgFloat(), points[0].y.svgFloat())
            for (index in 1 ..< points.size) lineTo(points[index].x.svgFloat(), points[index].y.svgFloat())
            if (closed) close()
        }
    }

    companion object {
        fun resolve(length: SvgLength, reference: Double): Double = length.value * when (length.unit) {
            SvgLengthUnit.None, SvgLengthUnit.Px -> 1.0
            SvgLengthUnit.Percent -> reference / 100
            SvgLengthUnit.In -> 96.0
            SvgLengthUnit.Cm -> 96.0 / 2.54
            SvgLengthUnit.Mm -> 96.0 / 25.4
            SvgLengthUnit.Pt -> 96.0 / 72
            SvgLengthUnit.Pc -> 16.0
            SvgLengthUnit.Em -> 16.0
            SvgLengthUnit.Ex -> 8.0
        }

        fun viewport(viewBox: SvgViewBox?, width: Double, height: Double, aspectRatio: String?): SvgMatrix {
            if (viewBox == null) return SvgMatrix.Identity
            val tokens = aspectRatio.orEmpty().trim().split(' ').filter { it.isNotEmpty() && it != "defer" }
            val align = tokens.firstOrNull() ?: "xMidYMid"
            val sx = width / viewBox.width
            val sy = height / viewBox.height
            if (align == "none") return SvgMatrix(a = sx, d = sy, e = -viewBox.minX * sx, f = -viewBox.minY * sy)
            val scale = if (tokens.getOrNull(1) == "slice") maxOf(sx, sy) else minOf(sx, sy)
            val x = when {
                align.startsWith("xMin") -> 0.0
                align.startsWith("xMax") -> 1.0
                else -> 0.5
            }
            val y = when {
                align.endsWith("YMin") -> 0.0
                align.endsWith("YMax") -> 1.0
                else -> 0.5
            }
            return SvgMatrix(a = scale, d = scale, e = (width - viewBox.width * scale) * x - viewBox.minX * scale, f = (height - viewBox.height * scale) * y - viewBox.minY * scale)
        }
    }
}

internal fun Double.svgFloat(): Float = toFloat().also { require(it.isFinite()) { "SVG coordinate is out of range" } }

internal fun svgRect(x: Double, y: Double, width: Double, height: Double): Rect =
    Rect(x.svgFloat(), y.svgFloat(), (x + width).svgFloat(), (y + height).svgFloat())

internal fun SvgMatrix.composeMatrix(): Matrix = Matrix().also {
    it[0, 0] = a.svgFloat()
    it[0, 1] = b.svgFloat()
    it[1, 0] = c.svgFloat()
    it[1, 1] = d.svgFloat()
    it[3, 0] = e.svgFloat()
    it[3, 1] = f.svgFloat()
}

private fun SvgPathCommand.pathNode(): PathNode = when (this) {
    is SvgPathCommand.MoveTo -> if (relative) PathNode.RelativeMoveTo(x.svgFloat(), y.svgFloat()) else PathNode.MoveTo(x.svgFloat(), y.svgFloat())
    is SvgPathCommand.LineTo -> if (relative) PathNode.RelativeLineTo(x.svgFloat(), y.svgFloat()) else PathNode.LineTo(x.svgFloat(), y.svgFloat())
    is SvgPathCommand.HorizontalTo -> if (relative) PathNode.RelativeHorizontalTo(x.svgFloat()) else PathNode.HorizontalTo(x.svgFloat())
    is SvgPathCommand.VerticalTo -> if (relative) PathNode.RelativeVerticalTo(y.svgFloat()) else PathNode.VerticalTo(y.svgFloat())
    is SvgPathCommand.CurveTo -> if (relative) PathNode.RelativeCurveTo(x1.svgFloat(), y1.svgFloat(), x2.svgFloat(), y2.svgFloat(), x.svgFloat(), y.svgFloat())
        else PathNode.CurveTo(x1.svgFloat(), y1.svgFloat(), x2.svgFloat(), y2.svgFloat(), x.svgFloat(), y.svgFloat())
    is SvgPathCommand.SmoothCurveTo -> if (relative) PathNode.RelativeReflectiveCurveTo(x2.svgFloat(), y2.svgFloat(), x.svgFloat(), y.svgFloat())
        else PathNode.ReflectiveCurveTo(x2.svgFloat(), y2.svgFloat(), x.svgFloat(), y.svgFloat())
    is SvgPathCommand.QuadraticTo -> if (relative) PathNode.RelativeQuadTo(x1.svgFloat(), y1.svgFloat(), x.svgFloat(), y.svgFloat())
        else PathNode.QuadTo(x1.svgFloat(), y1.svgFloat(), x.svgFloat(), y.svgFloat())
    is SvgPathCommand.SmoothQuadraticTo -> if (relative) PathNode.RelativeReflectiveQuadTo(x.svgFloat(), y.svgFloat()) else PathNode.ReflectiveQuadTo(x.svgFloat(), y.svgFloat())
    is SvgPathCommand.ArcTo -> when {
        rx == 0.0 || ry == 0.0 -> if (relative) PathNode.RelativeLineTo(x.svgFloat(), y.svgFloat()) else PathNode.LineTo(x.svgFloat(), y.svgFloat())
        relative -> PathNode.RelativeArcTo(rx.svgFloat(), ry.svgFloat(), xAxisRotation.svgFloat(), largeArc, sweep, x.svgFloat(), y.svgFloat())
        else -> PathNode.ArcTo(rx.svgFloat(), ry.svgFloat(), xAxisRotation.svgFloat(), largeArc, sweep, x.svgFloat(), y.svgFloat())
    }
    SvgPathCommand.ClosePath -> PathNode.Close
}
