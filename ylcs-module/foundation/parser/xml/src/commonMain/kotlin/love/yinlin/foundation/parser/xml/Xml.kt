package love.yinlin.foundation.parser.xml

import org.intellij.lang.annotations.Language

class Xml(val configuration: XmlConfiguration = XmlConfiguration()) {
    fun reader(@Language("XML") source: String): XmlReader = XmlReader(source, configuration)

    fun reader(source: ByteArray): XmlReader = XmlReader(source.decodeToString(), configuration)

    companion object {
        val Default: Xml = Xml()

        fun reader(@Language("XML") source: String): XmlReader = Default.reader(source)
        fun reader(source: ByteArray): XmlReader = Default.reader(source)
    }
}
