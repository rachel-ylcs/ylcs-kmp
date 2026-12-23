package love.yinlin.foundation.parser.svg

data class SvgPolygon(
    val points: List<SvgPoint>,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement()
