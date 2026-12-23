package love.yinlin.foundation.parser.xml

/**
 * 按事件逐个读取 XML 的拉式解析器。
 *
 * 解析器校验标签配对、属性引号、实体引用与命名空间绑定，并执行深度与属性数量上限。
 * 自闭合标签只产生 [XmlEvent.StartElement]（`empty = true`），不产生结束事件。
 */
class XmlReader(source: String, val configuration: XmlConfiguration = XmlConfiguration()) {
    private val source: String = if (source.startsWith('\uFEFF')) source.substring(1) else source

    private var index = 0
    private var line = 1
    private var column = 1
    private var previousWasCarriageReturn = false
    private var finished = false
    private var validated = false
    private var sawDoctype = false
    private var rootState = RootState.None

    private val elementStack = ArrayList<OpenElement>()

    val depth: Int get() = elementStack.size
    val position: XmlPosition get() = XmlPosition(index, line, column)

    fun next(): XmlEvent? {
        if (finished) return null
        if (!validated) {
            validateCharacters()
            validated = true
        }
        while (true) {
            if (index >= source.length) {
                if (elementStack.isNotEmpty()) fail("Unclosed element '<${elementStack.last().qualifiedName}>'")
                if (rootState == RootState.None) fail("XML document has no root element")
                finished = true
                return null
            }

            val startPosition = position()
            if (source[index] != '<') {
                val text = readText()
                if (rootState != RootState.Inside) {
                    if (text.any { !it.isXmlWhitespace() }) fail("Text is not allowed outside the root element", startPosition)
                    continue
                }
                return XmlEvent.Text(text, startPosition)
            }

            if (startsWith("<!--")) {
                skipComment(startPosition)
                continue
            }
            if (startsWith("<?")) {
                skipProcessingInstruction(startPosition)
                continue
            }
            if (startsWith("<![CDATA[")) {
                if (elementStack.isEmpty()) fail("CDATA section is not allowed outside the root element", startPosition)
                return readCData(startPosition)
            }
            if (startsWith("<!DOCTYPE")) {
                if (rootState != RootState.None || elementStack.isNotEmpty()) fail("DOCTYPE must appear before the root element", startPosition)
                if (sawDoctype) fail("Multiple DOCTYPE declarations", startPosition)
                skipDoctype(startPosition)
                continue
            }
            if (startsWith("<!")) fail("Unsupported markup declaration", startPosition)
            if (startsWith("</")) return readEndTag(startPosition)
            return readStartTag(startPosition)
        }
    }

    private fun position(): XmlPosition = XmlPosition(index, line, column)

    private fun fail(message: String, at: XmlPosition = position()): Nothing =
        throw XmlParseException(message, at.line, at.column, at.offset)

    private fun consume(): Char {
        val c = source[index++]
        when (c) {
            '\r' -> {
                line++
                column = 1
                previousWasCarriageReturn = true
            }
            '\n' -> {
                if (previousWasCarriageReturn) previousWasCarriageReturn = false
                else {
                    line++
                    column = 1
                }
            }
            else -> {
                column++
                previousWasCarriageReturn = false
            }
        }
        return c
    }

    private fun advance(count: Int) {
        repeat(count) { consume() }
    }

    private fun startsWith(prefix: String): Boolean = source.startsWith(prefix, index)

    private fun skipWhitespace(): Boolean {
        val start = index
        while (index < source.length && source[index].isXmlWhitespace()) consume()
        return index > start
    }

    private fun readName(role: String): String {
        if (index >= source.length || !isXmlNameStartChar(source[index])) fail("Expected $role name")
        val start = index
        consume()
        while (index < source.length && isXmlNameChar(source[index])) consume()
        return source.substring(start, index)
    }

    private fun readText(): String {
        val builder = StringBuilder()
        while (index < source.length && source[index] != '<') {
            if (startsWith("]]>")) fail("']]>' is not allowed in character data")
            val c = source[index]
            when {
                c == '&' -> builder.append(readEntityReference())
                c == '\r' -> {
                    consume()
                    if (index < source.length && source[index] == '\n') consume()
                    builder.append('\n')
                }
                else -> builder.append(consume())
            }
        }
        return builder.toString()
    }

    private fun readAttributeValue(quote: Char, attributePosition: XmlPosition): String {
        val builder = StringBuilder()
        while (true) {
            if (index >= source.length) fail("Unterminated attribute value", attributePosition)
            val c = source[index]
            if (c == quote) {
                consume()
                break
            }
            when {
                c == '<' -> fail("'<' is not allowed in an attribute value")
                c == '&' -> builder.append(readEntityReference())
                c == '\r' -> {
                    consume()
                    if (index < source.length && source[index] == '\n') consume()
                    builder.append(' ')
                }
                c == '\n' || c == '\t' -> {
                    consume()
                    builder.append(' ')
                }
                else -> builder.append(consume())
            }
        }
        return builder.toString()
    }

    private fun readEntityReference(): String {
        val start = position()
        consume()
        val nameStart = index
        while (index < source.length) {
            val c = source[index]
            if (c == ';') break
            if (c == '<' || c == '&' || c.isXmlWhitespace()) fail("Invalid entity reference", start)
            consume()
        }
        if (index >= source.length) fail("Unterminated entity reference", start)
        val name = source.substring(nameStart, index)
        if (name.isEmpty()) fail("Empty entity reference", start)
        if (name[0] != '#') {
            if (!isXmlNameStartChar(name[0]) || name.any { !isXmlNameChar(it) }) fail("Invalid entity reference '&$name;'", start)
        }
        consume()
        return decodeEntity(name, start)
    }

    private fun decodeEntity(name: String, at: XmlPosition): String {
        when (name) {
            "lt" -> return "<"
            "gt" -> return ">"
            "amp" -> return "&"
            "quot" -> return "\""
            "apos" -> return "'"
        }
        if (!name.startsWith("#")) fail("Unknown entity '&$name;'", at)
        val codePoint: Int
        if (name.length > 1 && name[1] == 'x') {
            if (name.length == 2) fail("Invalid character reference '&$name;'", at)
            var value = 0L
            for (position in 2 ..< name.length) {
                val digit = hexDigitValue(name[position])
                if (digit < 0) fail("Invalid character reference '&$name;'", at)
                value = value * 16 + digit
                if (value > 0x10FFFF) fail("Character reference '&$name;' is out of range", at)
            }
            codePoint = value.toInt()
        } else {
            if (name.length == 1) fail("Invalid character reference '&$name;'", at)
            var value = 0L
            for (position in 1 ..< name.length) {
                val c = name[position]
                if (!c.isAsciiDigit()) fail("Invalid character reference '&$name;'", at)
                value = value * 10 + (c - '0')
                if (value > 0x10FFFF) fail("Character reference '&$name;' is out of range", at)
            }
            codePoint = value.toInt()
        }
        if (!isXmlChar(codePoint)) fail("Invalid XML character reference '&$name;'", at)
        return if (codePoint <= 0xFFFF) codePoint.toChar().toString()
        else buildString {
            val offset = codePoint - 0x10000
            append(((offset shr 10) + 0xD800).toChar())
            append(((offset and 0x3FF) + 0xDC00).toChar())
        }
    }

    private fun readStartTag(startPosition: XmlPosition): XmlEvent.StartElement {
        if (elementStack.isEmpty() && rootState == RootState.Closed) fail("Multiple root elements", startPosition)
        consume()
        val rawName = readName("element")
        val rawAttributes = ArrayList<RawAttribute>()
        var empty = false

        while (true) {
            val whitespaceStart = index
            skipWhitespace()
            if (index >= source.length) fail("Unterminated start tag '<$rawName>'", startPosition)
            if (source[index] == '>') {
                consume()
                break
            }
            if (source[index] == '/') {
                if (index + 1 >= source.length || source[index + 1] != '>') fail("Expected '>' after '/'", position())
                consume()
                consume()
                empty = true
                break
            }
            if (index == whitespaceStart) fail("Expected whitespace before attribute", position())

            val attributePosition = position()
            val rawAttributeName = readName("attribute")
            skipWhitespace()
            if (index >= source.length || source[index] != '=') fail("Expected '=' after attribute '$rawAttributeName'", position())
            consume()
            skipWhitespace()
            if (index >= source.length || (source[index] != '"' && source[index] != '\'')) fail("Expected a quoted value for attribute '$rawAttributeName'", position())
            val quote = consume()
            val value = readAttributeValue(quote, attributePosition)

            if (rawAttributes.any { it.name == rawAttributeName }) fail("Duplicate attribute '$rawAttributeName'", attributePosition)
            if (rawAttributes.size + 1 > configuration.maxAttributes) fail("Element '<$rawName>' exceeds the maximum attribute count of ${configuration.maxAttributes}", attributePosition)
            rawAttributes += RawAttribute(rawAttributeName, value, attributePosition)
        }

        val newScope = HashMap<String, String>(elementStack.lastOrNull()?.scope ?: emptyMap())
        for (raw in rawAttributes) {
            if (raw.name == "xmlns") {
                if (raw.value == XML_NAMESPACE) fail("The XML namespace cannot be declared as the default namespace", raw.position)
                if (raw.value == XMLNS_NAMESPACE) fail("The XMLNS namespace cannot be declared as the default namespace", raw.position)
                newScope[""] = raw.value
            } else if (raw.name.startsWith("xmlns:")) {
                val prefix = raw.name.substring(6)
                if (prefix.isEmpty() || prefix.contains(':') || !prefix.all(::isXmlNameChar)) fail("Invalid namespace prefix in '${raw.name}'", raw.position)
                if (prefix == "xmlns") fail("The 'xmlns' prefix cannot be declared", raw.position)
                if (raw.value.isEmpty()) fail("Namespace prefix '$prefix' cannot be bound to an empty URI", raw.position)
                if (prefix == "xml") {
                    if (raw.value != XML_NAMESPACE) fail("The 'xml' prefix must be bound to '$XML_NAMESPACE'", raw.position)
                } else {
                    if (raw.value == XML_NAMESPACE) fail("Prefix '$prefix' cannot be bound to the XML namespace", raw.position)
                    if (raw.value == XMLNS_NAMESPACE) fail("Prefix '$prefix' cannot be bound to the XMLNS namespace", raw.position)
                }
                newScope[prefix] = raw.value
            }
        }

        val elementParts = splitQName(rawName, "element", startPosition)
        val elementNamespace = when {
            elementParts.prefix == null -> newScope[""]?.takeIf { it.isNotEmpty() }
            elementParts.prefix == "xml" -> XML_NAMESPACE
            elementParts.prefix == "xmlns" -> fail("Element name '$rawName' must not use the 'xmlns' prefix", startPosition)
            else -> newScope[elementParts.prefix] ?: fail("Unbound namespace prefix '${elementParts.prefix}' on element '$rawName'", startPosition)
        }
        val elementName = XmlName(elementParts.localName, elementParts.prefix, elementNamespace)

        val resolvedAttributes = ArrayList<XmlAttribute>(rawAttributes.size)
        val expandedNames = HashSet<String>()
        for (raw in rawAttributes) {
            if (raw.name == "xmlns") {
                resolvedAttributes += XmlAttribute(XmlName("xmlns", null, XMLNS_NAMESPACE), raw.value, true)
                continue
            }
            if (raw.name.startsWith("xmlns:")) {
                resolvedAttributes += XmlAttribute(XmlName(raw.name.substring(6), "xmlns", XMLNS_NAMESPACE), raw.value, true)
                continue
            }
            val parts = splitQName(raw.name, "attribute", raw.position)
            val namespace = when {
                parts.prefix == null -> null
                parts.prefix == "xml" -> XML_NAMESPACE
                else -> newScope[parts.prefix] ?: fail("Unbound namespace prefix '${parts.prefix}' on attribute '${raw.name}'", raw.position)
            }
            val expandedKey = "${namespace.orEmpty()}|${parts.localName}"
            if (!expandedNames.add(expandedKey)) fail("Duplicate expanded attribute name '${raw.name}'", raw.position)
            resolvedAttributes += XmlAttribute(XmlName(parts.localName, parts.prefix, namespace), raw.value)
        }

        val depth = elementStack.size + 1
        if (depth > configuration.maxDepth) fail("Maximum XML depth of ${configuration.maxDepth} exceeded", startPosition)

        if (elementStack.isEmpty()) rootState = if (empty) RootState.Closed else RootState.Inside
        if (!empty) elementStack += OpenElement(elementName, rawName, newScope)
        return XmlEvent.StartElement(elementName, resolvedAttributes, empty, startPosition)
    }

    private fun readEndTag(startPosition: XmlPosition): XmlEvent.EndElement {
        consume()
        consume()
        val rawName = readName("end tag")
        skipWhitespace()
        if (index >= source.length || source[index] != '>') fail("Expected '>' to close end tag '$rawName'", position())
        consume()
        if (elementStack.isEmpty()) fail("Unexpected end tag '$rawName'", startPosition)

        val open = elementStack.removeAt(elementStack.lastIndex)
        if (open.qualifiedName != rawName) fail("End tag '$rawName' does not match open element '${open.qualifiedName}'", startPosition)
        if (elementStack.isEmpty()) rootState = RootState.Closed
        return XmlEvent.EndElement(open.name, startPosition)
    }

    private fun readCData(startPosition: XmlPosition): XmlEvent.CData {
        advance(9)
        val builder = StringBuilder()
        while (index < source.length) {
            if (startsWith("]]>")) {
                advance(3)
                return XmlEvent.CData(builder.toString(), startPosition)
            }
            val c = consume()
            if (c == '\r') {
                if (index < source.length && source[index] == '\n') consume()
                builder.append('\n')
            } else builder.append(c)
        }
        fail("Unterminated CDATA section", startPosition)
    }

    private fun skipComment(startPosition: XmlPosition) {
        advance(4)
        while (index < source.length) {
            if (startsWith("-->")) {
                advance(3)
                return
            }
            if (startsWith("--")) fail("'--' is not allowed inside a comment", position())
            consume()
        }
        fail("Unterminated comment", startPosition)
    }

    private fun skipProcessingInstruction(startPosition: XmlPosition) {
        advance(2)
        val targetPosition = position()
        if (index >= source.length || !isXmlNameStartChar(source[index])) fail("Expected processing instruction target", targetPosition)
        val target = readName("processing instruction target")
        if (target.equals("xml", ignoreCase = true)) {
            if (target != "xml" || startPosition.offset != 0) fail("XML declaration is only allowed at the start of the document", startPosition)
            readXmlDeclaration(startPosition)
            return
        }
        if (!startsWith("?>")) {
            if (index >= source.length || !source[index].isXmlWhitespace()) fail("Expected whitespace after processing instruction target '$target'", position())
        }
        while (index < source.length) {
            if (startsWith("?>")) {
                advance(2)
                return
            }
            consume()
        }
        fail("Unterminated processing instruction", startPosition)
    }

    private fun readXmlDeclaration(startPosition: XmlPosition) {
        var seenVersion = false
        var seenEncoding = false
        var seenStandalone = false
        var hadWhitespace = skipWhitespace()
        while (true) {
            if (startsWith("?>")) {
                advance(2)
                break
            }
            if (!hadWhitespace) fail("Expected whitespace in XML declaration", position())
            val namePosition = position()
            val name = readName("XML declaration attribute")
            skipWhitespace()
            if (index >= source.length || source[index] != '=') fail("Expected '=' after '$name' in XML declaration", position())
            consume()
            skipWhitespace()
            if (index >= source.length || (source[index] != '"' && source[index] != '\'')) fail("Expected a quoted value for '$name' in XML declaration", position())
            val quote = consume()
            val valueStart = position()
            val value = readAttributeValue(quote, valueStart)
            when (name) {
                "version" -> {
                    if (seenVersion || seenEncoding || seenStandalone) fail("Unexpected 'version' in XML declaration", namePosition)
                    if (value != "1.0") fail("Unsupported XML version '$value'", namePosition)
                    seenVersion = true
                }
                "encoding" -> {
                    if (!seenVersion || seenEncoding || seenStandalone) fail("Unexpected 'encoding' in XML declaration", namePosition)
                    if (value.isEmpty() || !value[0].isAsciiLetter() || value.any { !(it.isAsciiLetter() || it.isAsciiDigit() || it == '.' || it == '_' || it == '-') }) fail("Invalid encoding name '$value'", namePosition)
                    seenEncoding = true
                }
                "standalone" -> {
                    if (!seenVersion || seenStandalone) fail("Unexpected 'standalone' in XML declaration", namePosition)
                    if (value != "yes" && value != "no") fail("Invalid standalone value '$value'", namePosition)
                    seenStandalone = true
                }
                else -> fail("Unknown XML declaration attribute '$name'", namePosition)
            }
            hadWhitespace = skipWhitespace()
        }
        if (!seenVersion) fail("XML declaration requires a 'version' attribute", startPosition)
    }

    private fun skipDoctype(startPosition: XmlPosition) {
        advance(9)
        if (index >= source.length || !source[index].isXmlWhitespace()) fail("Expected whitespace after '<!DOCTYPE'", position())
        skipWhitespace()
        readName("DOCTYPE root element")
        sawDoctype = true
        var bracketDepth = 0
        var quote: Char? = null
        while (index < source.length) {
            val c = source[index]
            if (quote != null) {
                consume()
                if (c == quote) quote = null
                continue
            }
            when (c) {
                '"', '\'' -> {
                    quote = c
                    consume()
                }
                '[' -> {
                    bracketDepth++
                    consume()
                }
                ']' -> {
                    if (bracketDepth == 0) fail("Unexpected ']' in DOCTYPE declaration", position())
                    bracketDepth--
                    consume()
                }
                '>' -> {
                    consume()
                    if (bracketDepth == 0) return
                }
                else -> consume()
            }
        }
        fail("Unterminated DOCTYPE declaration", startPosition)
    }

    private fun validateCharacters() {
        var position = 0
        var currentLine = 1
        var currentColumn = 1
        var previousCarriageReturn = false
        while (position < source.length) {
            val c = source[position]
            if (c.isHighSurrogate()) {
                if (position + 1 >= source.length || !source[position + 1].isLowSurrogate()) throw XmlParseException("Unpaired surrogate in XML document", currentLine, currentColumn, position)
                position += 2
                currentColumn += 2
                previousCarriageReturn = false
                continue
            }
            if (c.isLowSurrogate()) throw XmlParseException("Unpaired surrogate in XML document", currentLine, currentColumn, position)
            if (!isXmlChar(c.code)) throw XmlParseException("Invalid XML character U+${c.code.toString(16).uppercase().padStart(4, '0')}", currentLine, currentColumn, position)
            position++
            when (c) {
                '\r' -> {
                    currentLine++
                    currentColumn = 1
                    previousCarriageReturn = true
                }
                '\n' -> {
                    if (!previousCarriageReturn) {
                        currentLine++
                        currentColumn = 1
                    }
                    previousCarriageReturn = false
                }
                else -> {
                    currentColumn++
                    previousCarriageReturn = false
                }
            }
        }
    }

    private fun splitQName(raw: String, role: String, at: XmlPosition): QNameParts {
        val first = raw.indexOf(':')
        if (first < 0) return QNameParts(null, raw)
        if (first == 0 || first == raw.length - 1 || raw.indexOf(':', first + 1) >= 0) fail("Invalid $role name '$raw'", at)
        return QNameParts(raw.substring(0, first), raw.substring(first + 1))
    }

    private enum class RootState { None, Inside, Closed }

    private class RawAttribute(val name: String, val value: String, val position: XmlPosition)

    private class OpenElement(val name: XmlName, val qualifiedName: String, val scope: MutableMap<String, String>)

    private class QNameParts(val prefix: String?, val localName: String)

    companion {
        private const val XML_NAMESPACE = "http://www.w3.org/XML/1998/namespace"
        private const val XMLNS_NAMESPACE = "http://www.w3.org/2000/xmlns/"
    }
}

private fun Char.isXmlWhitespace(): Boolean = this == ' ' || this == '\t' || this == '\n' || this == '\r'

private fun Char.isAsciiDigit(): Boolean = this in '0' .. '9'

private fun Char.isAsciiLetter(): Boolean = this in 'A' .. 'Z' || this in 'a' .. 'z'

private fun isXmlNameStartChar(c: Char): Boolean = c == ':' || c == '_' || c in 'A' .. 'Z' || c in 'a' .. 'z' ||
    c in '\u00C0' .. '\u00D6' || c in '\u00D8' .. '\u00F6' || c in '\u00F8' .. '\u02FF' ||
    c in '\u0370' .. '\u037D' || c in '\u037F' .. '\u1FFF' || c in '\u200C' .. '\u200D' ||
    c in '\u2070' .. '\u218F' || c in '\u2C00' .. '\u2FEF' || c in '\u3001' .. '\uD7FF' ||
    c in '\uF900' .. '\uFDCF' || c in '\uFDF0' .. '\uFFFD'

private fun isXmlNameChar(c: Char): Boolean = isXmlNameStartChar(c) || c.isAsciiDigit() || c == '-' || c == '.' || c == '\u00B7' ||
    c in '\u0300' .. '\u036F' || c in '\u203F' .. '\u2040'

private fun hexDigitValue(c: Char): Int = when (c) {
    in '0' .. '9' -> c - '0'
    in 'a' .. 'f' -> c - 'a' + 10
    in 'A' .. 'F' -> c - 'A' + 10
    else -> -1
}

private fun isXmlChar(codePoint: Int): Boolean = codePoint == 0x9 || codePoint == 0xA || codePoint == 0xD ||
    codePoint in 0x20 .. 0xD7FF || codePoint in 0xE000 .. 0xFFFD || codePoint in 0x10000 .. 0x10FFFF
