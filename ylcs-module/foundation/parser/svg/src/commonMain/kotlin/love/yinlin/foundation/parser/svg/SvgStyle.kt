package love.yinlin.foundation.parser.svg

data class SvgStyle(
    val fill: String? = null,
    val fillOpacity: Double? = null,
    val fillRule: String? = null,
    val stroke: String? = null,
    val strokeOpacity: Double? = null,
    val strokeWidth: SvgLength? = null,
    val strokeLineCap: String? = null,
    val strokeLineJoin: String? = null,
    val strokeMiterLimit: Double? = null,
    val strokeDashArray: List<SvgLength>? = null,
    val strokeDashOffset: SvgLength? = null,
    val opacity: Double? = null,
    val color: String? = null,
)
