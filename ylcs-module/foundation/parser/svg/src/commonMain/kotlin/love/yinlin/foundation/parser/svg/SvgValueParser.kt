package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

internal object SvgValueParser {
    fun parseLength(text: String, position: XmlPosition): SvgLength {
        val reader = SvgNumberReader(text, position)
        val length = reader.readLength()
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("Unexpected content in length '$text'")
        return length
    }

    fun parseNumber(text: String, position: XmlPosition): Double {
        val reader = SvgNumberReader(text, position)
        val value = reader.readNumber()
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("Unexpected content in number '$text'")
        return value
    }

    fun parseOpacity(text: String, position: XmlPosition): Double {
        val reader = SvgNumberReader(text, position)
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
        val reader = SvgNumberReader(text, position)
        val values = ArrayList<SvgLength>()
        while (true) {
            reader.skipSeparators()
            if (reader.atEnd()) break
            values += reader.readLength()
        }
        if (values.isEmpty()) reader.fail("Expected at least one length")
        return values
    }

    fun parsePoints(text: String, position: XmlPosition): List<SvgPoint> {
        val reader = SvgNumberReader(text, position)
        val points = ArrayList<SvgPoint>()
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
        val reader = SvgNumberReader(text, position)
        val minX = reader.readNumber()
        val minY = reader.readNumber()
        val width = reader.readNumber()
        val height = reader.readNumber()
        reader.skipWhitespace()
        if (!reader.atEnd()) reader.fail("viewBox must contain exactly four numbers")
        if (width <= 0 || height <= 0) svgFail("viewBox width and height must be positive", position)
        return SvgViewBox(minX, minY, width, height)
    }

    fun requireNonNegative(length: SvgLength, name: String, position: XmlPosition): SvgLength {
        if (length.value < 0) svgFail("Attribute '$name' must not be negative", position)
        return length
    }
}
