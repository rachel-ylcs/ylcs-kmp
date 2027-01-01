package love.yinlin.foundation.parser.xml

data class XmlName(
    val localName: String,
    val prefix: String? = null,
    val namespaceUri: String? = null,
) {
    val qualifiedName: String get() = if (prefix == null) localName else "$prefix:$localName"

    override fun toString(): String = qualifiedName
}
