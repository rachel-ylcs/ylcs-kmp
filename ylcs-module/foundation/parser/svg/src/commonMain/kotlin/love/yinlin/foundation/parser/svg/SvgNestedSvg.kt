package love.yinlin.foundation.parser.svg

data class SvgNestedSvg(
    val children: List<SvgElement> = [],
    val x: SvgLength = SvgLength(0.0),
    val y: SvgLength = SvgLength(0.0),
    val width: SvgLength? = null,
    val height: SvgLength? = null,
    val viewBox: SvgViewBox? = null,
    val preserveAspectRatio: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(width == null || width.value >= 0) { "Nested svg width must not be negative" }
        require(height == null || height.value >= 0) { "Nested svg height must not be negative" }
    }
}
