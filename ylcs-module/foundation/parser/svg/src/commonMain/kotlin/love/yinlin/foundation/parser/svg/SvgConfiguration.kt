package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlConfiguration
import love.yinlin.foundation.parser.xml.XmlPosition

data class SvgConfiguration(
    val xml: XmlConfiguration = XmlConfiguration(),
    val maxElements: Int = 100_000,
    val maxPathCommands: Int = 1_000_000,
) {
    init {
        require(maxElements > 0) { "maxElements must be positive" }
        require(maxPathCommands > 0) { "maxPathCommands must be positive" }
    }
}

internal fun svgFail(message: String, position: XmlPosition): Nothing =
    throw SvgParseException(message, position.line, position.column, position.offset)
