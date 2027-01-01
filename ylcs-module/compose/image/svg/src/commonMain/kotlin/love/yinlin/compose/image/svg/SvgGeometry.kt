package love.yinlin.compose.image.svg

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import love.yinlin.foundation.parser.svg.*
import kotlin.math.hypot
import kotlin.math.sqrt

@Stable
internal class SvgGeometry(val width: Double, val height: Double) {
    companion {
        internal fun svgFloat(value: Double): Float = value.toFloat().also { require(it.isFinite()) { "SVG coordinate is out of range" } }

        internal fun svgOffset(x: Double, y: Double): Offset = Offset(svgFloat(x), svgFloat(y))
        
        internal fun svgRect(x: Double, y: Double, width: Double, height: Double): Rect = Rect(svgFloat(x), svgFloat(y), svgFloat(x + width), svgFloat(y + height))

        private fun pathNode(command: SvgPathCommand): PathNode = when (command) {
            is SvgPathCommand.MoveTo -> if (command.relative) PathNode.RelativeMoveTo(svgFloat(command.x), svgFloat(command.y)) else PathNode.MoveTo(svgFloat(command.x), svgFloat(command.y))
            is SvgPathCommand.LineTo -> if (command.relative) PathNode.RelativeLineTo(svgFloat(command.x), svgFloat(command.y)) else PathNode.LineTo(svgFloat(command.x), svgFloat(command.y))
            is SvgPathCommand.HorizontalTo -> if (command.relative) PathNode.RelativeHorizontalTo(svgFloat(command.x)) else PathNode.HorizontalTo(svgFloat(command.x))
            is SvgPathCommand.VerticalTo -> if (command.relative) PathNode.RelativeVerticalTo(svgFloat(command.y)) else PathNode.VerticalTo(svgFloat(command.y))
            is SvgPathCommand.CurveTo -> if (command.relative) PathNode.RelativeCurveTo(svgFloat(command.x1), svgFloat(command.y1), svgFloat(command.x2), svgFloat(command.y2), svgFloat(command.x), svgFloat(command.y))
            else PathNode.CurveTo(svgFloat(command.x1), svgFloat(command.y1), svgFloat(command.x2), svgFloat(command.y2), svgFloat(command.x), svgFloat(command.y))
            is SvgPathCommand.SmoothCurveTo -> if (command.relative) PathNode.RelativeReflectiveCurveTo(svgFloat(command.x2), svgFloat(command.y2), svgFloat(command.x), svgFloat(command.y))
            else PathNode.ReflectiveCurveTo(svgFloat(command.x2), svgFloat(command.y2), svgFloat(command.x), svgFloat(command.y))
            is SvgPathCommand.QuadraticTo -> if (command.relative) PathNode.RelativeQuadTo(svgFloat(command.x1), svgFloat(command.y1), svgFloat(command.x), svgFloat(command.y))
            else PathNode.QuadTo(svgFloat(command.x1), svgFloat(command.y1), svgFloat(command.x), svgFloat(command.y))
            is SvgPathCommand.SmoothQuadraticTo -> if (command.relative) PathNode.RelativeReflectiveQuadTo(svgFloat(command.x), svgFloat(command.y)) else PathNode.ReflectiveQuadTo(svgFloat(command.x), svgFloat(command.y))
            is SvgPathCommand.ArcTo -> when {
                command.rx == 0.0 || command.ry == 0.0 -> if (command.relative) PathNode.RelativeLineTo(svgFloat(command.x), svgFloat(command.y)) else PathNode.LineTo(svgFloat(command.x), svgFloat(command.y))
                command.relative -> PathNode.RelativeArcTo(svgFloat(command.rx), svgFloat(command.ry), svgFloat(command.xAxisRotation), command.largeArc, command.sweep, svgFloat(command.x), svgFloat(command.y))
                else -> PathNode.ArcTo(svgFloat(command.rx), svgFloat(command.ry), svgFloat(command.xAxisRotation), command.largeArc, command.sweep, svgFloat(command.x), svgFloat(command.y))
            }
            SvgPathCommand.ClosePath -> PathNode.Close
        }
        
        internal fun convertComposeMatrix(matrix: SvgMatrix): Matrix {
            val composeMatrix = Matrix()
            composeMatrix[0, 0] = svgFloat(matrix.a)
            composeMatrix[0, 1] = svgFloat(matrix.b)
            composeMatrix[1, 0] = svgFloat(matrix.c)
            composeMatrix[1, 1] = svgFloat(matrix.d)
            composeMatrix[3, 0] = svgFloat(matrix.e)
            composeMatrix[3, 1] = svgFloat(matrix.f)
            return composeMatrix
        }
    }
    
    fun x(length: SvgLength): Double = resolve(length, width)
    fun y(length: SvgLength): Double = resolve(length, height)
    fun radius(length: SvgLength): Double = resolve(length, hypot(width, height) / sqrt(2.0))

    fun path(element: SvgElement): Path? = when (element) {
        is SvgPath -> PathParser().addPathNodes(element.commands.map { pathNode(it) }).toPath()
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
                    else addRoundRect(RoundRect(rect, CornerRadius(svgFloat(minOf(x(rx), w / 2)), svgFloat(minOf(y(ry), h / 2)))))
                }
            }
        }
        is SvgCircle -> oval(x(element.cx), y(element.cy), radius(element.r), radius(element.r))
        is SvgEllipse -> oval(x(element.cx), y(element.cy), x(element.rx), y(element.ry))
        is SvgLine -> Path().apply {
            moveTo(svgFloat(x(element.x1)), svgFloat(y(element.y1)))
            lineTo(svgFloat(x(element.x2)), svgFloat(y(element.y2)))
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
            moveTo(svgFloat(points[0].x), svgFloat(points[0].y))
            for (index in 1 ..< points.size) lineTo(svgFloat(points[index].x), svgFloat(points[index].y))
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
