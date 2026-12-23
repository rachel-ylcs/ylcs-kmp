package love.yinlin.foundation.parser.svg

data class SvgImage(
    val href: String,
    val x: SvgLength = SvgLength(0.0),
    val y: SvgLength = SvgLength(0.0),
    val width: SvgLength? = null,
    val height: SvgLength? = null,
    val preserveAspectRatio: String? = null,
    val crossOrigin: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(href.isNotEmpty()) { "Image href must not be empty" }
        require(width == null || width.value >= 0) { "Image width must not be negative" }
        require(height == null || height.value >= 0) { "Image height must not be negative" }
    }
}
