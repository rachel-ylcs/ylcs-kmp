package love.yinlin.foundation.parser.xml

/**
 * XML 拉式解析入口。
 */
class Xml(val configuration: XmlConfiguration = XmlConfiguration()) {
    fun reader(source: String): XmlReader = XmlReader(source, configuration)

    fun reader(source: ByteArray): XmlReader = XmlReader(source.decodeToString(), configuration)

    companion object {
        val Default: Xml = Xml()

        fun reader(source: String): XmlReader = Default.reader(source)
        fun reader(source: ByteArray): XmlReader = Default.reader(source)
    }
}
