package love.yinlin.foundation.parser.svg

data class SvgEllipse(
    val cx: SvgLength,
    val cy: SvgLength,
    val rx: SvgLength,
    val ry: SvgLength,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(rx.value >= 0 && ry.value >= 0) { "Ellipse radii must not be negative" }
    }
}
