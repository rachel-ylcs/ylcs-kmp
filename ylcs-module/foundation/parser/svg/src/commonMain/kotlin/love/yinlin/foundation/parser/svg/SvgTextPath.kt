package love.yinlin.foundation.parser.svg

data class SvgTextPath(
    val href: String,
    val content: List<SvgTextContent> = [],
    val startOffset: SvgLength? = null,
    val method: String? = null,
    val spacing: String? = null,
    val side: String? = null,
    val id: String? = null,
    val style: SvgStyle = SvgStyle(),
) : SvgTextContent()
