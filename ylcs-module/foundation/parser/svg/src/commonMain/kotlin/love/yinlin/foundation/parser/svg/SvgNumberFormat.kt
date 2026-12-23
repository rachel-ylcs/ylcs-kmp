package love.yinlin.foundation.parser.svg

internal fun formatSvgNumber(value: Double): String {
    if (value == 0.0) return "0"
    if (value.isNaN() || value.isInfinite()) return value.toString()
    if (value in -9_007_199_254_740_992.0 .. 9_007_199_254_740_992.0) {
        val integer = value.toLong()
        if (integer.toDouble() == value) return integer.toString()
    }
    return value.toString()
}
