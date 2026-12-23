package love.yinlin.foundation.parser.svg

/**
 * 变换列表，按从左到右组合为矩阵。
 */
class SvgTransform(operations: List<SvgTransformOperation>) {
    val operations: List<SvgTransformOperation> = operations.toList()
    val matrix: SvgMatrix = this.operations.fold(SvgMatrix.Identity) { current, operation -> current.times(operation.toMatrix()) }

    val isIdentity: Boolean get() = operations.isEmpty()

    override fun toString(): String = formatSvgTransform(this)

    override fun equals(other: Any?): Boolean = other is SvgTransform && operations == other.operations

    override fun hashCode(): Int = operations.hashCode()

    companion {
        val Identity: SvgTransform = SvgTransform([])
    }
}
