package love.yinlin.foundation.parser.svg

data class SvgLength(
    val value: Double,
    val unit: SvgLengthUnit = SvgLengthUnit.None,
) {
    companion {
        internal fun formatNumber(value: Double): String {
            if (value == 0.0) return "0"
            val small = value.toInt()
            if (small.toDouble() == value) return small.toString()
            if (value in -9_007_199_254_740_992.0 .. 9_007_199_254_740_992.0) {
                val integer = value.toLong()
                if (integer.toDouble() == value) return integer.toString()
            }
            return value.toString()
        }
    }

    init {
        require(!value.isNaN() && !value.isInfinite()) { "Length must be finite" }
    }

    val isZero: Boolean get() = value == 0.0

    override fun toString(): String = "${formatNumber(value)}${unit.symbol}"
}
