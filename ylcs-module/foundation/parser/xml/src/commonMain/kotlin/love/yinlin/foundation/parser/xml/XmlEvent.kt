package love.yinlin.foundation.parser.xml

import love.yinlin.foundation.parser.xml.XmlEvent.*

/**
 * XML 拉式解析事件。
 *
 * 注释、处理指令与 DOCTYPE 不产生事件；文本中的实体与换行会被规范化。
 */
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
