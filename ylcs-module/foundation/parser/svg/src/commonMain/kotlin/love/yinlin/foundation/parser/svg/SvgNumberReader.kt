package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

/**
 * SVG 数值列表扫描器；路径与变换均共享同一套数值与分隔符规则。
 */
internal class SvgNumberReader(private var source: String, private var position: XmlPosition) {
    var index: Int = 0

    var length: Int = source.length
        private set

    fun reset(text: String, at: XmlPosition, start: Int = 0, end: Int = text.length) {
        source = text
        position = at
        index = start
        length = end
    }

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
        while (index < length) {
            val c = source[index]
            if (c != ',' && (c in '!' .. '~' || !c.isWhitespace())) break
            index++
        }
    }

    fun readNumber(): Double {
        skipSeparators()
        val start = index
        val source = source
        val length = length
        val negative = index < length && source[index] == '-'
        if (index < length && (source[index] == '+' || source[index] == '-')) index++
        var digitCount = 0
        var fractionDigits = 0
        var significand = 0.0
        while (index < length && source[index].isSvgDigit()) {
            significand = significand * 10.0 + (source[index] - '0')
            index++
            digitCount++
        }
        if (index < length && source[index] == '.') {
            index++
            while (index < length && source[index].isSvgDigit()) {
                significand = significand * 10.0 + (source[index] - '0')
                index++
                fractionDigits++
            }
        }
        digitCount += fractionDigits
        if (digitCount == 0) fail("Expected a number")
        val endOfMantissa = index
        if (index < length && (source[index] == 'e' || source[index] == 'E')) {
            var lookahead = index + 1
            if (lookahead < length && (source[lookahead] == '+' || source[lookahead] == '-')) lookahead++
            if (lookahead < length && source[lookahead].isSvgDigit()) {
                index = lookahead
                while (index < length && source[index].isSvgDigit()) index++
            }
        }
        // Both operands are exact for up to 15 digits, so division rounds once.
        if (index == endOfMantissa && digitCount <= 15) {
            val value = if (fractionDigits == 0) significand else significand / POWERS_OF_TEN[fractionDigits]
            return if (negative) -value else value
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
        if (unitStart == index) return SvgLength(value, SvgLengthUnit.None)
        val unitName = source.substring(unitStart, index).lowercase()
        val unit = when (unitName) {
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

private val POWERS_OF_TEN: DoubleArray = [
    1.0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7,
    1e8, 1e9, 1e10, 1e11, 1e12, 1e13, 1e14, 1e15,
]

private fun Char.isSvgDigit(): Boolean = this in '0' .. '9'
