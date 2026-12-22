package love.yinlin.foundation.parser.properties

internal class PropertiesParser(source: String, private val configuration: PropertiesConfiguration) {
    private val source: String = if (source.startsWith('\uFEFF')) source.substring(1) else source
    private val entries: LinkedHashMap<String, String> = linkedMapOf()

    fun parse(): PropertiesDocument {
        var index = 0
        while (index < source.length) {
            while (index < source.length && isHorizontalWhitespace(source[index])) index++
            if (index >= source.length) break
            when (source[index]) {
                '\r', '\n' -> index += lineEndingLength(index)
                '#', '!' -> {
                    while (index < source.length && source[index] != '\r' && source[index] != '\n') index++
                    if (index < source.length) index += lineEndingLength(index)
                }
                else -> index = parseLogicalLine(index)
            }
        }
        return PropertiesDocument(entries)
    }

    private fun parseLogicalLine(start: Int): Int {
        var index = start
        val raw = StringBuilder()
        val offsets = ArrayList<Int>()
        while (true) {
            var trailingBackslashes = 0
            while (index < source.length) {
                val c = source[index]
                if (c == '\r' || c == '\n') break
                raw.append(c)
                offsets += index
                trailingBackslashes = if (c == '\\') trailingBackslashes + 1 else 0
                index++
            }
            if (index >= source.length) {
                processLine(raw.toString(), offsets, start, source.length)
                return source.length
            }
            val lineEnd = index
            if (trailingBackslashes % 2 == 1) {
                raw.setLength(raw.length - 1)
                offsets.removeAt(offsets.lastIndex)
                index += lineEndingLength(index)
                while (index < source.length && isHorizontalWhitespace(source[index])) index++
                if (index >= source.length) {
                    processLine(raw.toString(), offsets, start, source.length)
                    return source.length
                }
                continue
            }
            val next = index + lineEndingLength(index)
            processLine(raw.toString(), offsets, start, lineEnd)
            return next
        }
    }

    private fun processLine(raw: String, offsets: List<Int>, startOffset: Int, endOffset: Int) {
        var position = 0
        val key = StringBuilder()
        while (position < raw.length) {
            val c = raw[position]
            if (c == '\\') {
                position = decodeEscape(raw, position, key, offsets, endOffset)
                continue
            }
            if (c == '=' || c == ':' || isHorizontalWhitespace(c)) break
            key.append(c)
            position++
        }
        while (position < raw.length && isHorizontalWhitespace(raw[position])) position++
        if (position < raw.length && (raw[position] == '=' || raw[position] == ':')) position++
        while (position < raw.length && isHorizontalWhitespace(raw[position])) position++

        val value = StringBuilder()
        while (position < raw.length) {
            val c = raw[position]
            if (c == '\\') {
                position = decodeEscape(raw, position, value, offsets, endOffset)
                continue
            }
            value.append(c)
            position++
        }
        insertEntry(key.toString(), value.toString(), startOffset)
    }

    private fun decodeEscape(raw: String, start: Int, output: StringBuilder, offsets: List<Int>, endOffset: Int): Int {
        if (start + 1 >= raw.length) fail("Incomplete escape sequence", offsetAt(raw, start, offsets, endOffset))
        return when (val c = raw[start + 1]) {
            't' -> {
                output.append('\t')
                start + 2
            }
            'r' -> {
                output.append('\r')
                start + 2
            }
            'n' -> {
                output.append('\n')
                start + 2
            }
            'f' -> {
                output.append('\u000C')
                start + 2
            }
            'u' -> {
                if (start + 6 > raw.length) fail("Incomplete unicode escape", offsetAt(raw, start, offsets, endOffset))
                var code = 0
                for (index in start + 2 ..< start + 6) {
                    val digit = hexValue(raw[index])
                    if (digit < 0) fail("Invalid unicode escape", offsetAt(raw, index, offsets, endOffset))
                    code = (code shl 4) or digit
                }
                output.append(code.toChar())
                start + 6
            }
            else -> {
                output.append(c)
                start + 2
            }
        }
    }

    private fun insertEntry(key: String, value: String, startOffset: Int) {
        if (key in entries) {
            when (configuration.duplicateKeys) {
                PropertiesDuplicateKeyPolicy.Reject -> fail("Duplicate key '$key'", startOffset)
                PropertiesDuplicateKeyPolicy.FirstWins -> return
                PropertiesDuplicateKeyPolicy.LastWins -> entries[key] = value
            }
        }
        else entries[key] = value
    }

    private fun offsetAt(raw: String, rawIndex: Int, offsets: List<Int>, endOffset: Int): Int =
        if (rawIndex < offsets.size && rawIndex < raw.length) offsets[rawIndex] else endOffset

    private fun fail(message: String, offset: Int): Nothing {
        var line = 1
        var column = 1
        var index = 0
        while (index < offset && index < source.length) {
            when (source[index]) {
                '\r' -> {
                    if (index + 1 < source.length && source[index + 1] == '\n') index++
                    line++
                    column = 1
                }
                '\n' -> {
                    line++
                    column = 1
                }
                else -> column++
            }
            index++
        }
        throw PropertiesParseException(message, line, column, offset)
    }

    private fun lineEndingLength(at: Int): Int = when {
        at >= source.length -> 0
        source[at] == '\r' && at + 1 < source.length && source[at + 1] == '\n' -> 2
        else -> 1
    }

    private fun isHorizontalWhitespace(c: Char): Boolean = c == ' ' || c == '\t' || c == '\u000C'

    private fun hexValue(c: Char): Int = when (c) {
        in '0' .. '9' -> c - '0'
        in 'a' .. 'f' -> c - 'a' + 10
        in 'A' .. 'F' -> c - 'A' + 10
        else -> -1
    }
}
