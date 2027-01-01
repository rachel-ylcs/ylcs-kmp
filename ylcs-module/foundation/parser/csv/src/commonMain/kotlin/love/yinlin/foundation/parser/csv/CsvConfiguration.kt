package love.yinlin.foundation.parser.csv

/**
 * CSV 方言配置
 */
data class CsvConfiguration(
    val delimiter: Char = ',',
    val quote: Char = '"',
    val comment: Char? = null,
    val hasHeader: Boolean = true,
    val flexible: Boolean = false,
    val lineEnding: String = "\n",
) {
    init {
        require(delimiter != '\r' && delimiter != '\n') { "delimiter must not be a line break" }
        require(quote != '\r' && quote != '\n') { "quote must not be a line break" }
        require(delimiter != quote) { "delimiter and quote must differ" }
        require(comment == null || comment != delimiter) { "comment must differ from delimiter" }
        require(comment == null || (comment != '\r' && comment != '\n' && comment != quote)) { "comment must differ from quote and line breaks" }
        require(lineEnding == "\n" || lineEnding == "\r\n" || lineEnding == "\r") { "lineEnding must be one of \\n, \\r\\n or \\r" }
    }
}
