package love.yinlin.foundation.parser.svg

data class SvgGradientStop(
    val offset: Double = 0.0,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(offset in 0.0 .. 1.0) { "Gradient stop offset must be between 0 and 1" }
    }
}
