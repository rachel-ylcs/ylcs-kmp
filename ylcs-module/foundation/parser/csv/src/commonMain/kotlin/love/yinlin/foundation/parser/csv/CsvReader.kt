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

    private fun consumeLineBreakInto(builder: StringBuilder) {
        val start = index
        consumeLineBreak()
        builder.append(source, start, index)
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
            if (configuration.comment != null && peek() == configuration.comment) {
                while (!eof() && lineBreakLength() == 0) consumeChar()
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
            if (next == configuration.delimiter) {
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
        if (!eof() && peek() == configuration.quote) {
            val startLine = line
            val startColumn = column
            val startOffset = index
            consumeChar()
            val builder = StringBuilder()
            var closed = false
            while (!eof()) {
                if (lineBreakLength() > 0) {
                    consumeLineBreakInto(builder)
                    continue
                }
                val c = consumeChar()
                if (c == configuration.quote) {
                    if (!eof() && peek() == configuration.quote) {
                        consumeChar()
                        builder.append(configuration.quote)
                    }
                    else {
                        closed = true
                        break
                    }
                }
                else builder.append(c)
            }
            if (!closed) fail("Unterminated quoted field", startLine, startColumn, startOffset)
            if (!eof()) {
                val next = peek()
                if (next != configuration.delimiter && lineBreakLength() == 0) fail("Unexpected character after closing quote")
            }
            return builder.toString()
        }

        val builder = StringBuilder()
        while (!eof()) {
            if (lineBreakLength() > 0) break
            val c = peek()
            if (c == configuration.delimiter) break
            builder.append(consumeChar())
        }
        return builder.toString()
    }
}
