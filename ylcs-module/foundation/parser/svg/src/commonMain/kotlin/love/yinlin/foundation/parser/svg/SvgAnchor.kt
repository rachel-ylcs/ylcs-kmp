package love.yinlin.foundation.parser.svg

data class SvgAnchor(
    val children: List<SvgElement> = [],
    val href: String? = null,
    val target: String? = null,
    val download: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
