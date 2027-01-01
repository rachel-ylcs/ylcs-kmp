package love.yinlin.foundation.parser.properties

internal class PropertiesParser(source: String, private val configuration: PropertiesConfiguration) {
    private val source: String = if (source.startsWith('\uFEFF')) source.substring(1) else source
    private val entries: LinkedHashMap<String, String> = linkedMapOf()

    private fun parseLogicalLine(start: Int): Int {
        var end = start
        var keyEnd = -1

        while (end < source.length) {
            val c = source[end]
            if (c == '\r' || c == '\n') break
            if (c == '\\') return parseEscapedLine(start)
            if (keyEnd < 0 && (c == '=' || c == ':' || isHorizontalWhitespace(c))) keyEnd = end
            end++
        }

        if (keyEnd < 0) keyEnd = end
        var valueStart = keyEnd

        while (valueStart < end && isHorizontalWhitespace(source[valueStart])) valueStart++
        if (valueStart < end && (source[valueStart] == '=' || source[valueStart] == ':')) valueStart++
        while (valueStart < end && isHorizontalWhitespace(source[valueStart])) valueStart++

        insertEntry(source.substring(start, keyEnd), source.substring(valueStart, end), start)
        return end + lineEndingLength(end)
    }

    private fun parseEscapedLine(start: Int): Int {
        var end = start
        var slashes = 0

        while (end < source.length) {
            val c = source[end]
            if (c == '\r' || c == '\n') break
            slashes = if (c == '\\') slashes + 1 else 0
            end++
        }

        if (end == source.length || slashes % 2 == 0) {
            processLine(source, start, end, start, null)
            return end + lineEndingLength(end)
        }

        var index = start
        val raw = StringBuilder()
        val offsets: MutableList<Int> = []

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
                processLine(raw.toString(), 0, raw.length, start, offsets)
                return source.length
            }

            if (trailingBackslashes % 2 == 1) {
                raw.setLength(raw.length - 1)
                offsets.removeAt(offsets.lastIndex)
                index += lineEndingLength(index)

                while (index < source.length && isHorizontalWhitespace(source[index])) index++

                if (index >= source.length) {
                    processLine(raw.toString(), 0, raw.length, start, offsets)
                    return source.length
                }

                continue
            }

            val next = index + lineEndingLength(index)
            processLine(raw.toString(), 0, raw.length, start, offsets)
            return next
        }
    }

    private fun StringBuilder.decodeEscape(raw: String, start: Int, end: Int, offsets: List<Int>?): Int {
        if (start + 1 >= end) fail("Incomplete escape sequence", offsets?.get(start) ?: start)

        return when (val c = raw[start + 1]) {
            't' -> {
                append('\t')
                start + 2
            }
            'r' -> {
                append('\r')
                start + 2
            }
            'n' -> {
                append('\n')
                start + 2
            }
            'f' -> {
                append('\u000C')
                start + 2
            }
            'u' -> {
                if (end - start < 6) fail("Incomplete unicode escape", offsets?.get(start) ?: start)
                var code = 0
                for (index in start + 2 ..< start + 6) {
                    val digit = hexValue(raw[index])
                    if (digit < 0) fail("Invalid unicode escape", offsets?.get(index) ?: index)
                    code = (code shl 4) or digit
                }
                append(code.toChar())
                start + 6
            }
            else -> {
                append(c)
                start + 2
            }
        }
    }

    private fun processLine(raw: String, from: Int, end: Int, startOffset: Int, offsets: List<Int>?) {
        var position = from

        val key = buildString {
            while (position < end) {
                val c = raw[position]
                if (c == '\\') {
                    position = decodeEscape(raw, position, end, offsets)
                    continue
                }
                if (c == '=' || c == ':' || isHorizontalWhitespace(c)) break
                append(c)
                position++
            }

            while (position < end && isHorizontalWhitespace(raw[position])) position++
            if (position < end && (raw[position] == '=' || raw[position] == ':')) position++
            while (position < end && isHorizontalWhitespace(raw[position])) position++
        }

        val value = buildString {
            while (position < end) {
                val c = raw[position]
                if (c == '\\') {
                    position = decodeEscape(raw, position, end, offsets)
                    continue
                }
                append(c)
                position++
            }
        }

        insertEntry(key, value, startOffset)
    }

    private fun insertEntry(key: String, value: String, startOffset: Int) {
        if (configuration.duplicateKeys != PropertiesDuplicateKeyPolicy.LastWins && key in entries) {
            when (configuration.duplicateKeys) {
                PropertiesDuplicateKeyPolicy.Reject -> fail("Duplicate key '$key'", startOffset)
                PropertiesDuplicateKeyPolicy.FirstWins -> return
                PropertiesDuplicateKeyPolicy.LastWins -> Unit
            }
        }
        entries[key] = value
    }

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

        return PropertiesDocument.parsed(entries)
    }
}
