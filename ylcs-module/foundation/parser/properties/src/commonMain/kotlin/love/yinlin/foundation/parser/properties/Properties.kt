package love.yinlin.foundation.parser.properties

import org.intellij.lang.annotations.Language

class Properties(val configuration: PropertiesConfiguration = PropertiesConfiguration()) {
    fun parse(@Language("Properties") source: String): PropertiesDocument = PropertiesParser(source, configuration).parse()

    fun parse(source: ByteArray): PropertiesDocument = parse(decode(source))

    fun encodeToString(document: PropertiesDocument): String = PropertiesWriter().write(document)

    private fun decode(source: ByteArray): String = when (configuration.encoding) {
        PropertiesEncoding.ISO_8859_1 -> buildString(source.size) {
            for (byte in source) append((byte.toInt() and 0xFF).toChar())
        }
        PropertiesEncoding.UTF_8 -> source.decodeToString()
    }

    companion object {
        val Default: Properties = Properties()

        fun parse(@Language("Properties") source: String): PropertiesDocument = Default.parse(source)
        fun parse(source: ByteArray): PropertiesDocument = Default.parse(source)
        fun encodeToString(document: PropertiesDocument): String = Default.encodeToString(document)
    }
}
