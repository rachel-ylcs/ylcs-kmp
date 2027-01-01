package love.yinlin.foundation.parser.svg

import love.yinlin.foundation.parser.xml.XmlPosition

class SvgParseException internal constructor(
    message: String,
    val line: Int,
    val column: Int,
    val offset: Int,
) : IllegalArgumentException("$message at line $line, column $column.") {
    constructor(message: String, position: XmlPosition) : this(message, position.line, position.column, position.offset)
}
