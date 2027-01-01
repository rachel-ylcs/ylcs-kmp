package love.yinlin.foundation.parser.ini

internal class IniWriter {
    private fun requireValidSectionName(name: String) {
        require(name.isNotEmpty()) { "INI section name must not be empty" }
        require(!name.first().isWhitespace() && !name.last().isWhitespace()) { "INI section name must not have leading or trailing whitespace" }
        require(name.none { it == '\r' || it == '\n' || it == '[' || it == ']' }) { "INI section name contains invalid characters" }
    }

    private fun requireValidKey(key: String) {
        require(key.isNotEmpty()) { "INI key must not be empty" }
        require(!key.first().isWhitespace() && !key.last().isWhitespace()) { "INI key must not have leading or trailing whitespace" }
        require(key.none { it == '\r' || it == '\n' || it == '=' || it == ':' }) { "INI key contains invalid characters" }
        require(key[0] != ';' && key[0] != '#' && key[0] != '[') { "INI key must not start with a comment or section marker" }
    }

    private fun requireValidValue(value: String) {
        require(value.isEmpty() || !value.first().isWhitespace() && !value.last().isWhitespace()) { "INI value must not have leading or trailing whitespace" }
        require(value.none { it == '\r' || it == '\n' }) { "INI value must not contain line breaks" }
    }

    private fun StringBuilder.writeProperty(property: IniProperty) {
        requireValidKey(property.key)
        requireValidValue(property.value)
        append(property.key).append('=').append(property.value).append('\n')
    }

    fun write(document: IniDocument): String = buildString {
        for (section in document.sections) {
            val name = section.name
            if (name != null) {
                requireValidSectionName(name)
                append('[').append(name).append("]\n")
            }

            for (property in section.properties) {
                writeProperty(property)
            }
        }
    }
}
