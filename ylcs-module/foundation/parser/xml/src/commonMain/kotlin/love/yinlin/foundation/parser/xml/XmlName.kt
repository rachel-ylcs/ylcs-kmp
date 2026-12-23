package love.yinlin.foundation.parser.xml

/**
 * XML 限定名。[namespaceUri] 为 `null` 表示未绑定命名空间；
 * 未带前缀的属性即使存在默认命名空间也不会绑定命名空间。
 */
data class XmlName(
    val localName: String,
    val prefix: String? = null,
    val namespaceUri: String? = null,
) {
    val qualifiedName: String get() = if (prefix == null) localName else "$prefix:$localName"

    override fun toString(): String = qualifiedName
}
