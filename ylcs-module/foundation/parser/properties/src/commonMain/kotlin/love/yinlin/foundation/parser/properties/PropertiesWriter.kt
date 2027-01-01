package love.yinlin.foundation.parser.properties

internal class PropertiesWriter {
    companion {
        private const val HEX = "0123456789abcdef"
    }

    private fun StringBuilder.appendUnicode(c: Char) {
        append("\\u")
        val code = c.code
        for (shift in 12 downTo 0 step 4) {
            append(HEX[(code shr shift) and 15])
        }
    }

    private fun StringBuilder.appendEscaped(text: String, key: Boolean) {
        var start = 0

        while (start < text.length) {
            val c = text[start]
            if (c !in ' ' .. '~' || c == '\\' || c == ' ' && (key || start == 0) || key && (c == '=' || c == ':' || c == '#' || c == '!')) break
            start++
        }

        append(text, 0, start)
        var leading = start == 0

        for (index in start ..< text.length) {
            when (val c = text[index]) {
                '\\' -> {
                    append("\\\\")
                    leading = false
                }
                '\t' -> {
                    append("\\t")
                    leading = false
                }
                '\n' -> {
                    append("\\n")
                    leading = false
                }
                '\r' -> {
                    append("\\r")
                    leading = false
                }
                '\u000C' -> {
                    append("\\f")
                    leading = false
                }
                ' ' -> {
                    if (key || leading) append("\\ ") else append(' ')
                }
                '=', ':', '#', '!' -> {
                    if (key) append('\\')
                    append(c)
                    leading = false
                }
                else -> {
                    if (c.code in 0x20 .. 0x7E) append(c) else appendUnicode(c)
                    leading = false
                }
            }
        }
    }

    fun write(document: PropertiesDocument): String = buildString {
        for ([key, value] in document) {
            appendEscaped(key, key = true)
            append('=')
            appendEscaped(value, key = false)
            append('\n')
        }
    }
}
