package love.yinlin.foundation.parser.csv

/**
 * 逐记录读取 CSV 的读取器。
 *
 * 只处理记录级语法，不负责表头识别与列数一致性检查；这些规则由 [Csv.parse] 根据配置执行。
 */
class CsvReader(private val source: String, val configuration: CsvConfiguration = CsvConfiguration()) {
    private var index = 0
    private var line = 1
    private var column = 1
    private var finished = false
    private val delimiter = configuration.delimiter
    private val quote = configuration.quote
    private val comment = configuration.comment

    internal var recordLine = 1
        private set
    internal var recordColumn = 1
        private set
    internal var recordOffset = 0
        private set

    private fun eof(): Boolean = index >= source.length

    private fun peek(): Char = source[index]

    private fun consumeChar(): Char {
        val c = source[index++]
        column++
        return c
    }

    private fun lineBreakLength(): Int {
        if (eof()) return 0
        return when (peek()) {
            '\r' -> if (index + 1 < source.length && source[index + 1] == '\n') 2 else 1
            '\n' -> 1
            else -> 0
        }
    }

    private fun consumeLineBreak() {
        val length = lineBreakLength()
        if (length == 0) return
        index += length
        line++
        column = 1
    }

    private fun fail(message: String, atLine: Int = line, atColumn: Int = column, atOffset: Int = index): Nothing =
        throw CsvParseException(message, atLine, atColumn, atOffset)

    fun read(): CsvRecord? {
        if (finished) return null
        while (true) {
            if (eof()) {
                finished = true
                return null
            }
            if (lineBreakLength() > 0) {
                consumeLineBreak()
                continue
            }
            if (comment != null && peek() == comment) {
                while (index < source.length && source[index] != '\r' && source[index] != '\n') index++
                if (!eof()) consumeLineBreak()
                continue
            }
            break
        }

        recordLine = line
        recordColumn = column
        recordOffset = index

        val fields = ArrayList<String>()
        while (true) {
            fields += readField()
            if (eof()) break
            val next = peek()
            if (next == delimiter) {
                consumeChar()
                continue
            }
            if (lineBreakLength() > 0) {
                consumeLineBreak()
                break
            }
            fail("Unexpected character after quoted field")
        }
        return CsvRecord(fields)
    }

    private fun readField(): String {
        if (!eof() && peek() == quote) return readQuotedField()
        val start = index
        var end = start
        while (end < source.length) {
            val c = source[end]
            if (c == delimiter || c == '\r' || c == '\n') break
            end++
        }
        index = end
        column += end - start
        return source.substring(start, end)
    }

    private fun readQuotedField(): String {
        val startLine = line
        val startColumn = column
        val startOffset = index
        consumeChar()
        var start = index
        var buffer: StringBuilder? = null
        while (!eof()) {
            val c = peek()
            when {
                c == '\r' || c == '\n' -> consumeLineBreak()
                c != quote -> consumeChar()
                else -> {
                    val end = index
                    consumeChar()
                    if (!eof() && peek() == quote) {
                        val output = buffer ?: StringBuilder().also { buffer = it }
                        output.append(source, start, end + 1)
                        consumeChar()
                        start = index
                    }
                    else {
                        if (!eof() && peek() != delimiter && lineBreakLength() == 0) fail("Unexpected character after closing quote")
                        return buffer?.append(source, start, end)?.toString() ?: source.substring(start, end)
                    }
                }
            }
        }
        fail("Unterminated quoted field", startLine, startColumn, startOffset)
    }
}
