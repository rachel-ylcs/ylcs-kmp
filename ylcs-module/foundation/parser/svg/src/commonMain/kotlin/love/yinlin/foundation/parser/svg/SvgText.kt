package love.yinlin.foundation.parser.svg

data class SvgText(
    val content: List<SvgTextContent> = [],
    val x: List<SvgLength> = [],
    val y: List<SvgLength> = [],
    val dx: List<SvgLength> = [],
    val dy: List<SvgLength> = [],
    val rotate: List<Double> = [],
    val textLength: SvgLength? = null,
    val lengthAdjust: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        if (textLength != null) require(textLength.value >= 0) { "Text textLength must not be negative" }
    }
}
