package love.yinlin.foundation.parser.svg

data class SvgLength(
    val value: Double,
    val unit: SvgLengthUnit = SvgLengthUnit.None,
) {
    init {
        require(!value.isNaN() && !value.isInfinite()) { "Length must be finite" }
    }

    val isZero: Boolean get() = value == 0.0

    override fun toString(): String = "${formatSvgNumber(value)}${unit.symbol}"
}
