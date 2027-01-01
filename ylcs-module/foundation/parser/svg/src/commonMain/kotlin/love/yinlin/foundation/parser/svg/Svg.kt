package love.yinlin.foundation.parser.svg

import org.intellij.lang.annotations.Language

class Svg(val configuration: SvgConfiguration = SvgConfiguration()) {
    fun parse(@Language("SVG") source: String): SvgDocument = SvgParser(source, configuration).parse()

    fun parse(source: ByteArray): SvgDocument = parse(source.decodeToString())

    fun encodeToString(document: SvgDocument): String = SvgWriter().write(document)

    companion object {
        val Default: Svg = Svg()

        fun parse(@Language("SVG") source: String): SvgDocument = Default.parse(source)
        fun parse(source: ByteArray): SvgDocument = Default.parse(source)
        fun encodeToString(document: SvgDocument): String = Default.encodeToString(document)
    }
}
