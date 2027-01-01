package love.yinlin.foundation.parser.svg

class SvgTransform(operations: List<SvgTransformOperation>) {
    val operations: List<SvgTransformOperation> = operations.toList()
    val matrix: SvgMatrix = this.operations.fold(SvgMatrix.Identity) { current, operation -> current.times(operation.toMatrix()) }

    val isIdentity: Boolean get() = operations.isEmpty()

    override fun toString(): String = operations.joinToString(" ") { operation ->
        when (operation) {
            is SvgTransformOperation.Matrix -> "matrix(${SvgLength.formatNumber(operation.a)} ${SvgLength.formatNumber(operation.b)} ${SvgLength.formatNumber(operation.c)} ${SvgLength.formatNumber(operation.d)} ${SvgLength.formatNumber(operation.e)} ${SvgLength.formatNumber(operation.f)})"
            is SvgTransformOperation.Translate -> "translate(${SvgLength.formatNumber(operation.x)} ${SvgLength.formatNumber(operation.y)})"
            is SvgTransformOperation.Scale -> "scale(${SvgLength.formatNumber(operation.x)} ${SvgLength.formatNumber(operation.y)})"
            is SvgTransformOperation.Rotate -> if (operation.centerX == 0.0 && operation.centerY == 0.0) {
                "rotate(${SvgLength.formatNumber(operation.angle)})"
            } else {
                "rotate(${SvgLength.formatNumber(operation.angle)} ${SvgLength.formatNumber(operation.centerX)} ${SvgLength.formatNumber(operation.centerY)})"
            }
            is SvgTransformOperation.SkewX -> "skewX(${SvgLength.formatNumber(operation.angle)})"
            is SvgTransformOperation.SkewY -> "skewY(${SvgLength.formatNumber(operation.angle)})"
        }
    }

    override fun equals(other: Any?): Boolean = other is SvgTransform && operations == other.operations

    override fun hashCode(): Int = operations.hashCode()

    companion {
        val Identity: SvgTransform = SvgTransform([])
    }
}
