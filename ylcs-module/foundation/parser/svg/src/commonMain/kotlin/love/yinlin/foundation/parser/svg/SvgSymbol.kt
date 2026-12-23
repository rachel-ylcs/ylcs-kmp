package love.yinlin.foundation.parser.svg

data class SvgSymbol(
    val children: List<SvgElement> = [],
    val viewBox: SvgViewBox? = null,
    val preserveAspectRatio: String? = null,
    val width: SvgLength? = null,
    val height: SvgLength? = null,
    val refX: Double? = null,
    val refY: Double? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
