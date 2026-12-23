package love.yinlin.foundation.parser.svg

data class SvgPattern(
    val children: List<SvgElement> = [],
    val x: SvgLength? = null,
    val y: SvgLength? = null,
    val width: SvgLength? = null,
    val height: SvgLength? = null,
    val patternUnits: String? = null,
    val patternContentUnits: String? = null,
    val patternTransform: SvgTransform = SvgTransform.Identity,
    val viewBox: SvgViewBox? = null,
    val preserveAspectRatio: String? = null,
    val href: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
