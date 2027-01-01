package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

internal class SvgValueParser {
    companion {
        private val DIGIT_LENGTHS = Array(10) { SvgLength(it.toDouble()) }
    }

    private val reader = SvgNumberReader("", XmlPosition(0, 1, 1))

    fun parseLength(text: String, position: XmlPosition): SvgLength {
        if (text.length == 1 && text[0] in '0' .. '9') return DIGIT_LENGTHS[text[0].digitToInt()]
        reader.reset(text, position)
        val length = reader.readLength()
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("Unexpected content in length '$text'")
        return length
    }

    fun parseNumber(text: String, position: XmlPosition): Double {
        reader.reset(text, position)
        val value = reader.readNumber()
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("Unexpected content in number '$text'")
        return value
    }

    fun parseOpacity(text: String, position: XmlPosition): Double {
        reader.reset(text, position)
        var value = reader.readNumber()
        if (reader.index < reader.length && reader.current() == '%') {
            reader.advance()
            value /= 100.0
        }
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("Unexpected content in opacity '$text'")
        return value
    }

    fun parseLengthList(text: String, position: XmlPosition): List<SvgLength> {
        reader.reset(text, position)
        val values: MutableList<SvgLength> = []

        while (true) {
            reader.skipSeparators()
            if (reader.atEnd()) break
            values += reader.readLength()
        }

        if (values.isEmpty()) reader.fail("Expected at least one length")
        return values
    }

    fun parseNumberList(text: String, position: XmlPosition): List<Double> {
        reader.reset(text, position)
        val values: MutableList<Double> = []
        while (true) {
            reader.skipSeparators()
            if (reader.atEnd()) break
            values += reader.readNumber()
        }
        if (values.isEmpty()) reader.fail("Expected at least one number")
        return values
    }

    fun parseOffset(text: String, position: XmlPosition): Double {
        val value = parseOpacity(text, position)
        if (value !in 0.0 .. 1.0) throw SvgParseException("Gradient stop offset must be between 0 and 1", position)
        return value
    }

    fun parsePoints(text: String, position: XmlPosition): List<SvgPoint> {
        reader.reset(text, position)
        val points: MutableList<SvgPoint> = []
        while (true) {
            reader.skipSeparators()
            if (reader.atEnd()) break
            val x = reader.readNumber()
            val y = reader.readNumber()
            points += SvgPoint(x, y)
        }
        return points
    }

    fun parseViewBox(text: String, position: XmlPosition): SvgViewBox {
        reader.reset(text, position)
        val minX = reader.readNumber()
        val minY = reader.readNumber()
        val width = reader.readNumber()
        val height = reader.readNumber()
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("viewBox must contain exactly four numbers")
        if (width <= 0 || height <= 0) throw SvgParseException("viewBox width and height must be positive", position)
        return SvgViewBox(minX, minY, width, height)
    }

    fun requireNonNegative(length: SvgLength, name: String, position: XmlPosition): SvgLength {
        if (length.value < 0) throw SvgParseException("Attribute '$name' must not be negative", position)
        return length
    }
}
