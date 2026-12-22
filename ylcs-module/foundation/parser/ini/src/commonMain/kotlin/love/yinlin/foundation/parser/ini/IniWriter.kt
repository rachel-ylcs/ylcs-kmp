package love.yinlin.foundation.parser.ini

internal class IniWriter {
    fun write(document: IniDocument): String {
        val output = StringBuilder()
        for (section in document.sections) {
            val name = section.name
            if (name == null) {
                for (property in section.properties) writeProperty(output, property)
            }
            else {
                requireValidSectionName(name)
                output.append('[').append(name).append("]\n")
                for (property in section.properties) writeProperty(output, property)
            }
        }
        return output.toString()
    }

    private fun writeProperty(output: StringBuilder, property: IniProperty) {
        requireValidKey(property.key)
        requireValidValue(property.value)
        output.append(property.key).append('=').append(property.value).append('\n')
    }

    private fun requireValidSectionName(name: String) {
        require(name.isNotEmpty()) { "INI section name must not be empty" }
        require(name == name.trim()) { "INI section name must not have leading or trailing whitespace" }
        require('\r' !in name && '\n' !in name && '[' !in name && ']' !in name) { "INI section name contains invalid characters" }
    }

    private fun requireValidKey(key: String) {
        require(key.isNotEmpty()) { "INI key must not be empty" }
        require(key == key.trim()) { "INI key must not have leading or trailing whitespace" }
        require('\r' !in key && '\n' !in key && '=' !in key && ':' !in key) { "INI key contains invalid characters" }
        require(key[0] != ';' && key[0] != '#' && key[0] != '[') { "INI key must not start with a comment or section marker" }
    }

    private fun requireValidValue(value: String) {
        require(value == value.trim()) { "INI value must not have leading or trailing whitespace" }
        require('\r' !in value && '\n' !in value) { "INI value must not contain line breaks" }
    }
}
