package love.yinlin.foundation.parser.ini

internal class IniParser(source: String, private val configuration: IniConfiguration) {
    private val source: String = if (source.startsWith('\uFEFF')) source.substring(1) else source
    private val sections = ArrayList<MutableSection>()
    private val sectionsByName = HashMap<String, MutableSection>()
    private var global: MutableSection? = null
    private var current: MutableSection? = null
    private var lineStart = 0
    private var lineNumber = 1
    private var text = ""

    private class MutableSection(val name: String?, val entries: LinkedHashMap<String, String> = linkedMapOf())

    fun parse(): IniDocument {
        var index = 0
        var currentLine = 1
        while (index < source.length) {
            val start = index
            var end = index
            while (end < source.length && source[end] != '\r' && source[end] != '\n') end++
            lineStart = start
            lineNumber = currentLine
            text = source.substring(start, end)
            processLine()
            index = when {
                end >= source.length -> end
                source[end] == '\r' && end + 1 < source.length && source[end + 1] == '\n' -> end + 2
                else -> end + 1
            }
            currentLine++
        }
        return IniDocument(sections.map { section ->
            IniSection(section.name, section.entries.map { IniProperty(it.key, it.value) })
        })
    }

    private fun processLine() {
        var start = 0
        var end = text.length
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start == end) return
        when (text[start]) {
            ';', '#' -> return
            '[' -> parseSection(start, end)
            else -> parseEntry(start, end)
        }
    }

    private fun parseSection(start: Int, end: Int) {
        val close = text.indexOf(']', start + 1)
        if (close < 0 || close >= end) fail("Unterminated section header", start)
        val name = text.substring(start + 1, close).trim()
        if (name.isEmpty()) fail("Section name must not be empty", start + 1)
        if ('[' in name || ']' in name) fail("Invalid section name", start + 1)
        var trailing = close + 1
        while (trailing < end && text[trailing].isWhitespace()) trailing++
        if (trailing < end) fail("Unexpected content after section header", trailing)
        current = when {
            name !in sectionsByName -> MutableSection(name).also {
                sections += it
                sectionsByName[name] = it
            }
            configuration.duplicateSections == IniDuplicateSectionPolicy.Reject -> fail("Duplicate section '$name'", start)
            else -> sectionsByName.getValue(name)
        }
    }

    private fun parseEntry(start: Int, end: Int) {
        var separator = -1
        for (index in start ..< end) {
            val c = text[index]
            if (c == '=' || c == ':') {
                separator = index
                break
            }
        }
        if (separator < 0) fail("Missing key-value separator", start)
        val key = text.substring(start, separator).trim()
        if (key.isEmpty()) fail("Key must not be empty", start)
        val value = text.substring(separator + 1, end).trim()
        val section = current ?: run {
            if (!configuration.allowGlobalEntries) fail("Key '$key' is outside any section", start)
            global ?: MutableSection(null).also {
                global = it
                sections += it
            }
        }
        if (key in section.entries) {
            when (configuration.duplicateKeys) {
                IniDuplicateKeyPolicy.Reject -> fail("Duplicate key '$key'", start)
                IniDuplicateKeyPolicy.FirstWins -> return
                IniDuplicateKeyPolicy.LastWins -> section.entries[key] = value
            }
        }
        else section.entries[key] = value
    }

    private fun fail(message: String, atIndex: Int): Nothing =
        throw IniParseException(message, lineNumber, atIndex + 1, lineStart + atIndex)
}
