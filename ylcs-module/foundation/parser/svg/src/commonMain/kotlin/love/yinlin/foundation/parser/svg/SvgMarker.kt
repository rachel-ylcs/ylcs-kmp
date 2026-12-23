package love.yinlin.foundation.parser.svg

data class SvgMarker(
    val children: List<SvgElement> = [],
    val markerWidth: SvgLength? = null,
    val markerHeight: SvgLength? = null,
    val refX: Double? = null,
    val refY: Double? = null,
    val orient: String? = null,
    val markerUnits: String? = null,
    val viewBox: SvgViewBox? = null,
    val preserveAspectRatio: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(markerWidth == null || markerWidth.value >= 0) { "Marker width must not be negative" }
        require(markerHeight == null || markerHeight.value >= 0) { "Marker height must not be negative" }
    }
}
