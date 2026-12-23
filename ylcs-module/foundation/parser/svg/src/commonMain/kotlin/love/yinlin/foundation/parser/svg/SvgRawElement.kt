package love.yinlin.foundation.parser.svg

/**
 * 未专门建模的 SVG 元素，保留元素名、附加属性、子元素与文本内容。
 */
data class SvgRawElement(
    val name: String,
    val attributes: Map<String, String> = emptyMap(),
    val children: List<SvgElement> = [],
    val text: String? = null,
    override val id: String? = null,
    override val transform: SvgTransform = SvgTransform.Identity,
    override val style: SvgStyle = SvgStyle(),
) : SvgElement() {
    init {
        require(name.isNotEmpty()) { "Raw element name must not be empty" }
    }
}
