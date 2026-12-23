package love.yinlin.foundation.parser.svg

data class SvgLinearGradient(
    val children: List<SvgElement> = [],
    val x1: SvgLength? = null,
    val y1: SvgLength? = null,
    val x2: SvgLength? = null,
    val y2: SvgLength? = null,
    val gradientUnits: String? = null,
    val gradientTransform: SvgTransform = SvgTransform.Identity,
    val spreadMethod: String? = null,
    val href: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
