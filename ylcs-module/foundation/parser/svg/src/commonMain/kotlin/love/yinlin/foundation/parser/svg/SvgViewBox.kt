package love.yinlin.foundation.parser.svg

data class SvgViewBox(
    val minX: Double,
    val minY: Double,
    val width: Double,
    val height: Double,
) {
    init {
        require(width > 0 && height > 0) { "viewBox width and height must be positive" }
        require(!minX.isNaN() && !minY.isNaN() && !width.isNaN() && !height.isNaN()) { "viewBox values must be finite" }
    }
}
