package love.yinlin.foundation.parser.properties

internal class PropertiesWriter {
    private companion object {
        const val HEX = "0123456789abcdef"
    }

    fun write(document: PropertiesDocument): String {
        val output = StringBuilder()
        for ([key, value] in document) {
            output.append(escape(key, key = true))
            output.append('=')
            output.append(escape(value, key = false))
            output.append('\n')
        }
        return output.toString()
    }

    private fun escape(text: String, key: Boolean): String {
        val output = StringBuilder(text.length)
        var leading = true
        for (c in text) {
            when (c) {
                '\\' -> {
                    output.append("\\\\")
                    leading = false
                }
                '\t' -> {
                    output.append("\\t")
                    leading = false
                }
                '\n' -> {
                    output.append("\\n")
                    leading = false
                }
                '\r' -> {
                    output.append("\\r")
                    leading = false
                }
                '\u000C' -> {
                    output.append("\\f")
                    leading = false
                }
                ' ' -> {
                    if (key || leading) output.append("\\ ")
                    else output.append(' ')
                    if (!key) leading = leading && c == ' '
                }
                '=', ':', '#', '!' -> {
                    if (key) output.append('\\')
                    output.append(c)
                    leading = false
                }
                else -> {
                    if (c.code in 0x20 .. 0x7E) output.append(c) else appendUnicode(output, c)
                    leading = false
                }
            }
        }
        return output.toString()
    }

    private fun appendUnicode(output: StringBuilder, c: Char) {
        output.append("\\u")
        val code = c.code
        for (shift in 12 downTo 0 step 4) output.append(HEX[(code shr shift) and 15])
    }
}
