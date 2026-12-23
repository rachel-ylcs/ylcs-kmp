package love.yinlin.foundation.parser.svg

data class SvgTitle(val text: String) : SvgElement() {
    override val id: String? get() = null
    override val transform: SvgTransform get() = SvgTransform.Identity
    override val style: SvgStyle get() = SvgStyle()
}
