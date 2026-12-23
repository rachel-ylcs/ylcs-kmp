package love.yinlin.foundation.parser.svg

data class SvgLine(
    val x1: SvgLength,
    val y1: SvgLength,
    val x2: SvgLength,
    val y2: SvgLength,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
