package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

/**
 * SVG 数值列表扫描器；路径与变换均共享同一套数值与分隔符规则。
 */
internal class SvgNumberReader(private val source: String, private val position: XmlPosition) {
    var index: Int = 0

    val length: Int get() = source.length

    fun atEnd(): Boolean = index >= length

    fun current(): Char = source[index]

    fun advance() {
        index++
    }

    fun fail(message: String): Nothing = svgFail(message, position)

    fun skipWhitespace() {
        while (index < length && source[index].isWhitespace()) index++
    }

    fun skipSeparators() {
        while (index < length && (source[index].isWhitespace() || source[index] == ',')) index++
    }

    fun readNumber(): Double {
        skipSeparators()
        val start = index
        if (index < length && (source[index] == '+' || source[index] == '-')) index++
        var digitCount = 0
        while (index < length && source[index].isSvgDigit()) {
            index++
            digitCount++
        }
        if (index < length && source[index] == '.') {
            index++
            while (index < length && source[index].isSvgDigit()) {
                index++
                digitCount++
            }
        }
        if (digitCount == 0) fail("Expected a number")
        if (index < length && (source[index] == 'e' || source[index] == 'E')) {
            var lookahead = index + 1
            if (lookahead < length && (source[lookahead] == '+' || source[lookahead] == '-')) lookahead++
            if (lookahead < length && source[lookahead].isSvgDigit()) {
                index = lookahead
                while (index < length && source[index].isSvgDigit()) index++
            }
        }
        val text = source.substring(start, index)
        val value = text.toDoubleOrNull() ?: fail("Invalid number '$text'")
        if (value.isNaN() || value.isInfinite()) fail("Number '$text' is out of range")
        return value
    }

    fun readFlag(): Boolean {
        skipSeparators()
        if (index >= length) fail("Expected an arc flag")
        val c = source[index]
        if (c != '0' && c != '1') fail("Arc flag must be '0' or '1'")
        index++
        return c == '1'
    }

    fun readLength(): SvgLength {
        val value = readNumber()
        val unitStart = index
        while (index < length && (source[index].isLetter() || source[index] == '%')) index++
        val unitName = source.substring(unitStart, index).lowercase()
        val unit = when (unitName) {
            "" -> SvgLengthUnit.None
            "px" -> SvgLengthUnit.Px
            "em" -> SvgLengthUnit.Em
            "ex" -> SvgLengthUnit.Ex
            "pt" -> SvgLengthUnit.Pt
            "pc" -> SvgLengthUnit.Pc
            "cm" -> SvgLengthUnit.Cm
            "mm" -> SvgLengthUnit.Mm
            "in" -> SvgLengthUnit.In
            "%" -> SvgLengthUnit.Percent
            else -> fail("Unknown length unit '$unitName'")
        }
        return SvgLength(value, unit)
    }
}

private fun Char.isSvgDigit(): Boolean = this in '0' .. '9'
