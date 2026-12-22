package love.yinlin.foundation.parser.ini

class IniParseException internal constructor(
    message: String,
    val line: Int,
    val column: Int,
    val offset: Int,
) : IllegalArgumentException("$message at line $line, column $column.")
