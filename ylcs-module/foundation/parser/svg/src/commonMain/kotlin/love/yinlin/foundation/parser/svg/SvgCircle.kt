package love.yinlin.foundation.parser.svg

data class SvgCircle(
    val cx: SvgLength,
    val cy: SvgLength,
    val r: SvgLength,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(r.value >= 0) { "Circle radius must not be negative" }
    }
}
