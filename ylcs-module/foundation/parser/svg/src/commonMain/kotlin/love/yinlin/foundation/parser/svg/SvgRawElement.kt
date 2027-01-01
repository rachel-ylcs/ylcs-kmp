package love.yinlin.foundation.parser.svg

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
