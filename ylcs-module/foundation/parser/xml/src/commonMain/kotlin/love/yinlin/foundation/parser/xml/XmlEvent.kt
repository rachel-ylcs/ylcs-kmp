package love.yinlin.foundation.parser.xml

sealed class XmlEvent {
    abstract val position: XmlPosition

    data class StartElement(
        val name: XmlName,
        val attributes: List<XmlAttribute>,
        val empty: Boolean,
        override val position: XmlPosition,
    ) : XmlEvent()

    data class EndElement(
        val name: XmlName,
        override val position: XmlPosition,
    ) : XmlEvent()

    data class Text(
        val text: String,
        override val position: XmlPosition,
    ) : XmlEvent()

    data class CData(
        val text: String,
        override val position: XmlPosition,
    ) : XmlEvent()
}
