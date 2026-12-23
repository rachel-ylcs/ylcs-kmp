package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

internal object SvgTransformParser {
    fun parse(text: String, position: XmlPosition): SvgTransform {
        val operations = ArrayList<SvgTransformOperation>()
        var index = 0
        val length = text.length
        while (index < length) {
            while (index < length && (text[index].isWhitespace() || text[index] == ',')) index++
            if (index >= length) break

            val nameStart = index
            while (index < length && text[index].isLetter()) index++
            if (index == nameStart) svgFail("Expected a transform function", position)
            val name = text.substring(nameStart, index)

            while (index < length && text[index].isWhitespace()) index++
            if (index >= length || text[index] != '(') svgFail("Expected '(' after transform '$name'", position)
            index++
            val argumentsStart = index
            while (index < length && text[index] != ')') index++
            if (index >= length) svgFail("Unterminated transform '$name'", position)
            val argumentsText = text.substring(argumentsStart, index)
            index++
            operations += buildOperation(name, parseArguments(argumentsText, position), position)
        }
        return if (operations.isEmpty()) SvgTransform.Identity else SvgTransform(operations)
    }

    private fun parseArguments(text: String, position: XmlPosition): List<Double> {
        val reader = SvgNumberReader(text, position)
        val values = ArrayList<Double>()
        while (true) {
            reader.skipSeparators()
            if (reader.atEnd()) break
            values += reader.readNumber()
        }
        return values
    }

    private fun buildOperation(name: String, arguments: List<Double>, position: XmlPosition): SvgTransformOperation = when (name) {
        "matrix" -> {
            if (arguments.size != 6) svgFail("Transform 'matrix' expects 6 arguments", position)
            SvgTransformOperation.Matrix(arguments[0], arguments[1], arguments[2], arguments[3], arguments[4], arguments[5])
        }
        "translate" -> when (arguments.size) {
            1 -> SvgTransformOperation.Translate(arguments[0])
            2 -> SvgTransformOperation.Translate(arguments[0], arguments[1])
            else -> svgFail("Transform 'translate' expects 1 or 2 arguments", position)
        }
        "scale" -> when (arguments.size) {
            1 -> SvgTransformOperation.Scale(arguments[0])
            2 -> SvgTransformOperation.Scale(arguments[0], arguments[1])
            else -> svgFail("Transform 'scale' expects 1 or 2 arguments", position)
        }
        "rotate" -> when (arguments.size) {
            1 -> SvgTransformOperation.Rotate(arguments[0])
            3 -> SvgTransformOperation.Rotate(arguments[0], arguments[1], arguments[2])
            else -> svgFail("Transform 'rotate' expects 1 or 3 arguments", position)
        }
        "skewX" -> {
            if (arguments.size != 1) svgFail("Transform 'skewX' expects 1 argument", position)
            SvgTransformOperation.SkewX(arguments[0])
        }
        "skewY" -> {
            if (arguments.size != 1) svgFail("Transform 'skewY' expects 1 argument", position)
            SvgTransformOperation.SkewY(arguments[0])
        }
        else -> svgFail("Unknown transform '$name'", position)
    }
}
