package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

internal object SvgPathParser {
    private fun isPathCommand(c: Char): Boolean = c in "MmLlHhVvCcSsQqTtAaZz"

    fun parse(data: String, position: XmlPosition, maxCommands: Int): List<SvgPathCommand> {
        val reader = SvgNumberReader(data, position)
        val commands: MutableList<SvgPathCommand> = []
        var current = '\u0000'
        reader.skipWhitespace()

        while (!reader.atEnd()) {
            val c = reader.current()

            if (isPathCommand(c)) {
                reader.advance()
                current = c
            }
            else {
                if (current == '\u0000') reader.fail("Path data must start with a command")
                if (current == 'Z' || current == 'z') reader.fail("Expected a path command after ClosePath")
                if (c.isLetter()) reader.fail("Unknown path command '$c'")
                if (current == 'M') current = 'L'
                else if (current == 'm') current = 'l'
            }

            if (commands.isEmpty() && current != 'M' && current != 'm') reader.fail("Path data must start with a moveto command")

            val command = when (current) {
                'M', 'm' -> SvgPathCommand.MoveTo(reader.readNumber(), reader.readNumber(), current == 'm')
                'L', 'l' -> SvgPathCommand.LineTo(reader.readNumber(), reader.readNumber(), current == 'l')
                'H', 'h' -> SvgPathCommand.HorizontalTo(reader.readNumber(), current == 'h')
                'V', 'v' -> SvgPathCommand.VerticalTo(reader.readNumber(), current == 'v')
                'C', 'c' -> SvgPathCommand.CurveTo(reader.readNumber(), reader.readNumber(), reader.readNumber(), reader.readNumber(), reader.readNumber(), reader.readNumber(), current == 'c')
                'S', 's' -> SvgPathCommand.SmoothCurveTo(reader.readNumber(), reader.readNumber(), reader.readNumber(), reader.readNumber(), current == 's')
                'Q', 'q' -> SvgPathCommand.QuadraticTo(reader.readNumber(), reader.readNumber(), reader.readNumber(), reader.readNumber(), current == 'q')
                'T', 't' -> SvgPathCommand.SmoothQuadraticTo(reader.readNumber(), reader.readNumber(), current == 't')
                'A', 'a' -> {
                    val rx = reader.readNumber()
                    val ry = reader.readNumber()
                    val rotation = reader.readNumber()
                    val largeArc = reader.readFlag()
                    val sweep = reader.readFlag()
                    val x = reader.readNumber()
                    val y = reader.readNumber()
                    if (rx < 0 || ry < 0) reader.fail("Arc radii must not be negative")
                    SvgPathCommand.ArcTo(rx, ry, rotation, largeArc, sweep, x, y, current == 'a')
                }
                'Z', 'z' -> SvgPathCommand.ClosePath
                else -> reader.fail("Unknown path command '$current'")
            }

            commands += command
            if (commands.size > maxCommands) reader.fail("Path exceeds the maximum command count of $maxCommands")
            reader.skipWhitespace()
        }

        return commands
    }
}
