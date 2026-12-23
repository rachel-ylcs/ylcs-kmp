package love.yinlin.foundation.parser.svg

data class SvgClipPath(
    val children: List<SvgElement> = [],
    val clipPathUnits: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
