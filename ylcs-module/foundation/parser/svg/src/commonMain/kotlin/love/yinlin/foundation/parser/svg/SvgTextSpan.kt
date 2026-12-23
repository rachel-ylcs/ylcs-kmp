package love.yinlin.foundation.parser.svg

data class SvgTextSpan(
    val content: List<SvgTextContent> = [],
    val x: List<SvgLength> = [],
    val y: List<SvgLength> = [],
    val dx: List<SvgLength> = [],
    val dy: List<SvgLength> = [],
    val rotate: List<Double> = [],
    val textLength: SvgLength? = null,
    val lengthAdjust: String? = null,
    val id: String? = null,
    val style: SvgStyle = SvgStyle(),
) : SvgTextContent()
