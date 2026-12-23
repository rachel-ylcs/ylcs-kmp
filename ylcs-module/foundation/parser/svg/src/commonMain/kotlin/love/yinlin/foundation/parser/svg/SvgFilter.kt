package love.yinlin.foundation.parser.svg

data class SvgFilter(
    val children: List<SvgElement> = [],
    val x: SvgLength? = null,
    val y: SvgLength? = null,
    val width: SvgLength? = null,
    val height: SvgLength? = null,
    val filterUnits: String? = null,
    val primitiveUnits: String? = null,
    val href: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
