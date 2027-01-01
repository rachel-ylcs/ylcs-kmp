package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

internal object SvgTransformParser {
    private fun buildOperation(name: String, arguments: DoubleArray, count: Int, position: XmlPosition): SvgTransformOperation = when (name) {
        "matrix" -> {
            if (count != 6) throw SvgParseException("Transform 'matrix' expects 6 arguments", position)
            SvgTransformOperation.Matrix(arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5])
        }
        "translate" -> when (count) {
            1 -> SvgTransformOperation.Translate(arguments[0])
            2 -> SvgTransformOperation.Translate(arguments[0], arguments[1])
            else -> throw SvgParseException("Transform 'translate' expects 1 or 2 arguments", position)
        }
        "scale" -> when (count) {
            1 -> SvgTransformOperation.Scale(arguments[0])
            2 -> SvgTransformOperation.Scale(arguments[0], arguments[1])
            else -> throw SvgParseException("Transform 'scale' expects 1 or 2 arguments", position)
        }
        "rotate" -> when (count) {
            1 -> SvgTransformOperation.Rotate(arguments[0])
            3 -> SvgTransformOperation.Rotate(arguments[0], arguments[1], arguments[2])
            else -> throw SvgParseException("Transform 'rotate' expects 1 or 3 arguments", position)
        }
        "skewX" -> {
            if (count != 1) throw SvgParseException("Transform 'skewX' expects 1 argument", position)
            SvgTransformOperation.SkewX(arguments[0])
        }
        "skewY" -> {
            if (count != 1) throw SvgParseException("Transform 'skewY' expects 1 argument", position)
            SvgTransformOperation.SkewY(arguments[0])
        }
        else -> throw SvgParseException("Unknown transform '$name'", position)
    }

    fun parse(text: String, position: XmlPosition): SvgTransform {
        val operations: MutableList<SvgTransformOperation> = []
        val reader = SvgNumberReader(text, position)
        val arguments = DoubleArray(6)
        var index = 0
        val length = text.length

        while (index < length) {
            while (index < length && (text[index].isWhitespace() || text[index] == ',')) index++
            if (index >= length) break

            val nameStart = index

            while (index < length && text[index].isLetter()) index++

            if (index == nameStart) throw SvgParseException("Expected a transform function", position)
            val name = text.substring(nameStart, index)

            while (index < length && text[index].isWhitespace()) index++

            if (index >= length || text[index] != '(') throw SvgParseException("Expected '(' after transform '$name'", position)

            index++
            val argumentsStart = index

            while (index < length && text[index] != ')') index++

            if (index >= length) throw SvgParseException("Unterminated transform '$name'", position)
            reader.reset(text, position, argumentsStart, index)
            var count = 0

            while (true) {
                reader.skipSeparators()
                if (reader.atEnd()) break
                val argument = reader.readNumber()
                if (count < arguments.size) arguments[count] = argument
                count++
            }

            index++
            operations += buildOperation(name, arguments, count, position)
        }

        return if (operations.isEmpty()) SvgTransform.Identity else SvgTransform(operations)
    }
}
