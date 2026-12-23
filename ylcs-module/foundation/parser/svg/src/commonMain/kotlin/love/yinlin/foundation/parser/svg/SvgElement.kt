package love.yinlin.foundation.parser.svg

sealed class SvgElement {
    abstract val id: String?
    abstract val transform: SvgTransform
    abstract val style: SvgStyle
}
