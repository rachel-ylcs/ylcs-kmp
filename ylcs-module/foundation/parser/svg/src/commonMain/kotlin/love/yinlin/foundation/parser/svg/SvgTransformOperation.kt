package love.yinlin.foundation.parser.svg

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

sealed interface SvgTransformOperation {
    fun toMatrix(): SvgMatrix

    data class Matrix(
        val a: Double,
        val b: Double,
        val c: Double,
        val d: Double,
        val e: Double,
        val f: Double,
    ) : SvgTransformOperation {
        override fun toMatrix(): SvgMatrix = SvgMatrix(a, b, c, d, e, f)
    }

    data class Translate(
        val x: Double,
        val y: Double = 0.0,
    ) : SvgTransformOperation {
        override fun toMatrix(): SvgMatrix = SvgMatrix(e = x, f = y)
    }

    data class Scale(
        val x: Double,
        val y: Double = x,
    ) : SvgTransformOperation {
        override fun toMatrix(): SvgMatrix = SvgMatrix(a = x, d = y)
    }

    data class Rotate(
        val angle: Double,
        val centerX: Double = 0.0,
        val centerY: Double = 0.0,
    ) : SvgTransformOperation {
        override fun toMatrix(): SvgMatrix {
            val radians = angle * PI / 180.0
            val cosine = cos(radians)
            val sine = sin(radians)
            val rotation = SvgMatrix(cosine, sine, -sine, cosine, 0.0, 0.0)
            if (centerX == 0.0 && centerY == 0.0) return rotation
            val translate = SvgMatrix(e = centerX, f = centerY)
            val inverse = SvgMatrix(e = -centerX, f = -centerY)
            return translate.times(rotation).times(inverse)
        }
    }

    data class SkewX(val angle: Double) : SvgTransformOperation {
        override fun toMatrix(): SvgMatrix = SvgMatrix(c = tan(angle * PI / 180.0))
    }

    data class SkewY(val angle: Double) : SvgTransformOperation {
        override fun toMatrix(): SvgMatrix = SvgMatrix(b = tan(angle * PI / 180.0))
    }
}
