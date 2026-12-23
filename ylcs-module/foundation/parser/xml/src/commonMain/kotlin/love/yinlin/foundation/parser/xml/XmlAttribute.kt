package love.yinlin.foundation.parser.xml

data class XmlAttribute(
    val name: XmlName,
    val value: String,
    val isNamespaceDeclaration: Boolean = false,
)
