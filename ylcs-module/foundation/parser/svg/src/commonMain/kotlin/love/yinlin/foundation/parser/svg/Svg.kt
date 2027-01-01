package love.yinlin.foundation.parser.svg

import love.yinlin.exception.catchingNull
import love.yinlin.foundation.parser.xml.Xml
import love.yinlin.foundation.parser.xml.XmlEvent
import org.intellij.lang.annotations.Language

class Svg(val configuration: SvgConfiguration = SvgConfiguration()) {
    fun parse(@Language("SVG") source: String): SvgDocument = SvgParser(source, configuration).parse()

    fun parse(source: ByteArray): SvgDocument = parse(source.decodeToString())

    fun probeRoot(source: ByteArray): Boolean? {
        val root = catchingNull { Xml(configuration.xml).reader(source).next() } as? XmlEvent.StartElement ?: return null
        return SvgParser.isSvgRoot(root)
    }

    fun encodeToString(document: SvgDocument): String = SvgWriter().write(document)

    companion object {
        val Default: Svg = Svg()

        fun parse(@Language("SVG") source: String): SvgDocument = Default.parse(source)
        fun parse(source: ByteArray): SvgDocument = Default.parse(source)
        fun probeRoot(source: ByteArray): Boolean? = Default.probeRoot(source)
        fun encodeToString(document: SvgDocument): String = Default.encodeToString(document)
    }
}
