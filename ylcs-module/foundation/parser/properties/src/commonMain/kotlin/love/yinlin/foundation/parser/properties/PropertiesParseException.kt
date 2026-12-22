package love.yinlin.foundation.parser.properties

class PropertiesParseException internal constructor(
    message: String,
    val line: Int,
    val column: Int,
    val offset: Int,
) : IllegalArgumentException("$message at line $line, column $column.")
