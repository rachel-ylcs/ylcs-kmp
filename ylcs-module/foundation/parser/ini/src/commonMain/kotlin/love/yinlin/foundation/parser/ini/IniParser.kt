package love.yinlin.foundation.parser.ini

internal class IniParser(source: String, private val configuration: IniConfiguration) {
    private val source: String = if (source.startsWith('\uFEFF')) source.substring(1) else source
    private val sections: MutableList<MutableSection> = []
    private val sectionsByName = HashMap<String, MutableSection>()
    private var global: MutableSection? = null
    private var current: MutableSection? = null
    private var lineStart = 0
    private var lineNumber = 1

    private class MutableSection(val name: String?) {
        val properties = ArrayList<IniProperty>(4)
        private var indices: HashMap<String, Int>? = null

        fun indexOf(key: String): Int {
            val index = indices
            if (index != null) return index[key] ?: -1
            for (i in properties.indices) {
                if (properties[i].key == key) return i
            }
            return -1
        }

        fun add(property: IniProperty) {
            val index = indices
            if (index != null) index[property.key] = properties.size
            properties += property
            if (properties.size == 8) {
                indices = HashMap<String, Int>(16).apply {
                    for (i in properties.indices) put(properties[i].key, i)
                }
            }
        }
    }

    fun parse(): IniDocument {
        var index = 0
        var currentLine = 1

        while (index < source.length) {
            val start = index
            var end = index

            while (end < source.length && source[end] != '\r' && source[end] != '\n') end++

            lineStart = start
            lineNumber = currentLine
            processLine(start, end)
            index = when {
                end >= source.length -> end
                source[end] == '\r' && end + 1 < source.length && source[end + 1] == '\n' -> end + 2
                else -> end + 1
            }
            currentLine++
        }

        return IniDocument.parsed(sections.map { section ->
            IniSection.parsed(section.name, section.properties)
        })
    }

    private fun processLine(from: Int, to: Int) {
        var start = from
        var end = to
        while (start < end && source[start].isWhitespace()) start++
        while (end > start && source[end - 1].isWhitespace()) end--
        if (start == end) return

        when (source[start]) {
            ';', '#' -> return
            '[' -> parseSection(start, end)
            else -> parseEntry(start, end)
        }
    }

    private fun parseSection(start: Int, end: Int) {
        val close = source.indexOf(']', start + 1)
        if (close !in 0 ..< end) fail("Unterminated section header", start)
        val name = trimmed(start + 1, close)
        if (name.isEmpty()) fail("Section name must not be empty", start + 1)
        if ('[' in name || ']' in name) fail("Invalid section name", start + 1)
        var trailing = close + 1

        while (trailing < end && source[trailing].isWhitespace()) trailing++

        if (trailing < end) fail("Unexpected content after section header", trailing)
        val existing = sectionsByName[name]

        current = when {
            existing == null -> MutableSection(name).also {
                sections += it
                sectionsByName[name] = it
            }
            configuration.duplicateSections == IniDuplicateSectionPolicy.Reject -> fail("Duplicate section '$name'", start)
            else -> existing
        }
    }

    private fun parseEntry(start: Int, end: Int) {
        var separator = -1

        for (index in start ..< end) {
            val c = source[index]
            if (c == '=' || c == ':') {
                separator = index
                break
            }
        }

        if (separator < 0) fail("Missing key-value separator", start)
        val key = trimmed(start, separator)
        if (key.isEmpty()) fail("Key must not be empty", start)
        val value = trimmed(separator + 1, end)

        val section = current ?: run {
            if (!configuration.allowGlobalEntries) fail("Key '$key' is outside any section", start)
            global ?: MutableSection(null).also {
                global = it
                sections += it
            }
        }

        val existing = section.indexOf(key)
        if (existing >= 0) {
            when (configuration.duplicateKeys) {
                IniDuplicateKeyPolicy.Reject -> fail("Duplicate key '$key'", start)
                IniDuplicateKeyPolicy.FirstWins -> return
                IniDuplicateKeyPolicy.LastWins -> section.properties[existing] = IniProperty(key, value)
            }
        }
        else section.add(IniProperty(key, value))
    }

    private fun trimmed(from: Int, to: Int): String {
        var start = from
        var end = to
        while (start < end && source[start].isWhitespace()) start++
        while (end > start && source[end - 1].isWhitespace()) end--
        return source.substring(start, end)
    }

    private fun fail(message: String, atIndex: Int): Nothing = throw IniParseException(message, lineNumber, atIndex - lineStart + 1, atIndex)
}
