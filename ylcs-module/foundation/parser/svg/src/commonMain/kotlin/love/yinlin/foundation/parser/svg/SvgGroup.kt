package love.yinlin.foundation.parser.svg

data class SvgGroup(
    val children: List<SvgElement> = [],
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
