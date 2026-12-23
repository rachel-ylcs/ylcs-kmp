package love.yinlin.foundation.parser.svg

sealed class SvgPathCommand {
    abstract val relative: Boolean

    data class MoveTo(
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class LineTo(
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class HorizontalTo(
        val x: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class VerticalTo(
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class CurveTo(
        val x1: Double,
        val y1: Double,
        val x2: Double,
        val y2: Double,
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class SmoothCurveTo(
        val x2: Double,
        val y2: Double,
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class QuadraticTo(
        val x1: Double,
        val y1: Double,
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class SmoothQuadraticTo(
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data class ArcTo(
        val rx: Double,
        val ry: Double,
        val xAxisRotation: Double,
        val largeArc: Boolean,
        val sweep: Boolean,
        val x: Double,
        val y: Double,
        override val relative: Boolean = false,
    ) : SvgPathCommand()

    data object ClosePath : SvgPathCommand() {
        override val relative: Boolean get() = false
    }
}
