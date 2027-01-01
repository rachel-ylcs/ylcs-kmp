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
    val display: String? = null,
    val visibility: String? = null,
    val clipPath: String? = null,
    val clipRule: String? = null,
    val mask: String? = null,
    val filter: String? = null,
    val markerStart: String? = null,
    val markerMid: String? = null,
    val markerEnd: String? = null,
    val fontFamily: String? = null,
    val fontSize: String? = null,
    val fontStyle: String? = null,
    val fontWeight: String? = null,
    val textAnchor: String? = null,
    val textDecoration: String? = null,
    val dominantBaseline: String? = null,
    val letterSpacing: String? = null,
    val wordSpacing: String? = null,
    val stopColor: String? = null,
    val stopOpacity: Double? = null,
) {
    companion {
        val Empty = SvgStyle()
    }
}
