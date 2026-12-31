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
    private val nameCache = arrayOfNulls<RawName>(64)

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

            when (source.getOrNull(index + 1)) {
                '/' -> return readEndTag(startPosition)
                '?' -> skipProcessingInstruction(startPosition)
                '!' -> when {
                    startsWith("<!--") -> skipComment(startPosition)
                    startsWith("<![CDATA[") -> {
                        if (elementStack.isEmpty()) fail("CDATA section is not allowed outside the root element", startPosition)
                        return readCData(startPosition)
                    }
                    startsWith("<!DOCTYPE") -> {
                        if (rootState != RootState.None || elementStack.isNotEmpty()) fail("DOCTYPE must appear before the root element", startPosition)
                        if (sawDoctype) fail("Multiple DOCTYPE declarations", startPosition)
                        skipDoctype(startPosition)
                    }
                    else -> fail("Unsupported markup declaration", startPosition)
                }
                else -> return readStartTag(startPosition)
            }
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

    private fun readName(role: String): String = readRawName(role).text

    private fun readRawName(role: String): RawName {
        if (index >= source.length || !isXmlNameStartChar(source[index])) fail("Expected $role name")
        val start = index
        var end = start + 1
        var hash = source[start].code
        while (end < source.length) {
            val c = source[end]
            if (!isXmlNameChar(c)) break
            hash = hash * 31 + c.code
            end++
        }
        advancePlain(end)
        val slot = hash and (nameCache.size - 1)
        val cached = nameCache[slot]
        if (cached != null && cached.text.length == end - start && source.regionMatches(start, cached.text, 0, cached.text.length)) return cached
        return RawName(source.substring(start, end)).also { nameCache[slot] = it }
    }

    private fun advancePlain(end: Int) {
        if (end == index) return
        column += end - index
        index = end
        previousWasCarriageReturn = false
    }

    private fun readText(): String {
        val start = index
        var end = start
        while (end < source.length) {
            val c = source[end]
            if (c == '<' || c == '&' || c == '\r' || c == '\n' || c == ']') break
            end++
        }
        advancePlain(end)
        if (index == source.length || source[index] == '<') return source.substring(start, end)
        val builder = StringBuilder().append(source, start, end)
        while (index < source.length && source[index] != '<') {
            val c = source[index]
            if (c == ']' && startsWith("]]>")) fail("']]>' is not allowed in character data")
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

    private fun readAttributeValue(quote: Char, attributeOffset: Int): String {
        val start = index
        var end = start
        while (end < source.length) {
            val c = source[end]
            if (c == quote || c == '<' || c == '&' || c == '\r' || c == '\n' || c == '\t') break
            end++
        }
        advancePlain(end)
        if (index == source.length) failAt(attributeOffset, "Unterminated attribute value")
        if (source[index] == quote) {
            consume()
            return source.substring(start, end)
        }
        val builder = StringBuilder().append(source, start, end)
        while (true) {
            if (index >= source.length) failAt(attributeOffset, "Unterminated attribute value")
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
        val element = readRawName("element")
        val rawName = element.text
        val attributes = ArrayList<XmlAttribute>()
        var pending: ArrayList<PendingAttribute>? = null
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

            val attributeOffset = index
            val attributeLine = line
            val attributeColumn = column
            val attributeName = readRawName("attribute")
            val rawAttributeName = attributeName.text
            skipWhitespace()
            if (index >= source.length || source[index] != '=') fail("Expected '=' after attribute '$rawAttributeName'", position())
            consume()
            skipWhitespace()
            if (index >= source.length || (source[index] != '"' && source[index] != '\'')) fail("Expected a quoted value for attribute '$rawAttributeName'", position())
            val quote = consume()
            val value = readAttributeValue(quote, attributeOffset)

            if (attributes.any { it.name.localName == rawAttributeName }) failAt(attributeOffset, "Duplicate attribute '$rawAttributeName'")
            if (attributes.size >= configuration.maxAttributes) failAt(attributeOffset, "Element '<$rawName>' exceeds the maximum attribute count of ${configuration.maxAttributes}")
            val colon = attributeName.colon
            if (colon >= 0 || rawAttributeName == "xmlns") {
                val deferred = pending ?: ArrayList<PendingAttribute>().also { pending = it }
                deferred += PendingAttribute(attributes.size, colon, XmlPosition(attributeOffset, attributeLine, attributeColumn))
            }
            attributes += XmlAttribute(attributeName.withoutNamespace, value)
        }

        val parentScope = elementStack.lastOrNull()?.scope ?: emptyMap()
        var declarations: HashMap<String, String>? = null
        for (entry in pending.orEmpty()) {
            val attribute = attributes[entry.index]
            val name = attribute.name.localName
            if (name == "xmlns") {
                if (attribute.value == XML_NAMESPACE) fail("The XML namespace cannot be declared as the default namespace", entry.position)
                if (attribute.value == XMLNS_NAMESPACE) fail("The XMLNS namespace cannot be declared as the default namespace", entry.position)
                val scope = declarations ?: HashMap(parentScope).also { declarations = it }
                scope[""] = attribute.value
                attributes[entry.index] = XmlAttribute(XmlName("xmlns", null, XMLNS_NAMESPACE), attribute.value, true)
            } else if (entry.colon == 5 && name.startsWith("xmlns:")) {
                val prefix = name.substring(6)
                if (prefix.isEmpty() || prefix.contains(':') || !prefix.all(::isXmlNameChar)) fail("Invalid namespace prefix in '$name'", entry.position)
                if (prefix == "xmlns") fail("The 'xmlns' prefix cannot be declared", entry.position)
                if (attribute.value.isEmpty()) fail("Namespace prefix '$prefix' cannot be bound to an empty URI", entry.position)
                if (prefix == "xml") {
                    if (attribute.value != XML_NAMESPACE) fail("The 'xml' prefix must be bound to '$XML_NAMESPACE'", entry.position)
                } else {
                    if (attribute.value == XML_NAMESPACE) fail("Prefix '$prefix' cannot be bound to the XML namespace", entry.position)
                    if (attribute.value == XMLNS_NAMESPACE) fail("Prefix '$prefix' cannot be bound to the XMLNS namespace", entry.position)
                }
                val scope = declarations ?: HashMap(parentScope).also { declarations = it }
                scope[prefix] = attribute.value
                attributes[entry.index] = XmlAttribute(XmlName(prefix, "xmlns", XMLNS_NAMESPACE), attribute.value, true)
            }
        }

        val newScope = declarations ?: parentScope
        val elementName = if (element.colon < 0) element.withNamespace(newScope[""]?.takeIf { it.isNotEmpty() })
        else {
            val parts = splitQName(rawName, "element", startPosition, element.colon)
            val namespace = when (parts.prefix) {
                "xml" -> XML_NAMESPACE
                "xmlns" -> fail("Element name '$rawName' must not use the 'xmlns' prefix", startPosition)
                else -> newScope[parts.prefix] ?: fail("Unbound namespace prefix '${parts.prefix}' on element '$rawName'", startPosition)
            }
            XmlName(parts.localName, parts.prefix, namespace)
        }

        val deferred = pending.orEmpty()
        for (i in deferred.indices) {
            val entry = deferred[i]
            val attribute = attributes[entry.index]
            if (attribute.isNamespaceDeclaration) continue
            val name = attribute.name.localName
            val parts = splitQName(name, "attribute", entry.position, entry.colon)
            val namespace = when {
                parts.prefix == "xml" -> XML_NAMESPACE
                else -> newScope[parts.prefix] ?: fail("Unbound namespace prefix '${parts.prefix}' on attribute '$name'", entry.position)
            }
            for (j in 0 ..< i) {
                val other = attributes[deferred[j].index]
                if (!other.isNamespaceDeclaration && other.name.namespaceUri == namespace && other.name.localName == parts.localName) {
                    fail("Duplicate expanded attribute name '$name'", entry.position)
                }
            }
            attributes[entry.index] = XmlAttribute(XmlName(parts.localName, parts.prefix, namespace), attribute.value)
        }

        val depth = elementStack.size + 1
        if (depth > configuration.maxDepth) fail("Maximum XML depth of ${configuration.maxDepth} exceeded", startPosition)

        if (elementStack.isEmpty()) rootState = if (empty) RootState.Closed else RootState.Inside
        if (!empty) elementStack += OpenElement(elementName, rawName, newScope)
        return XmlEvent.StartElement(elementName, attributes, empty, startPosition)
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
            val value = readAttributeValue(quote, index)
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
        while (position < source.length) {
            val c = source[position]
            when {
                c in ' ' .. '\uD7FF' || c in '\uE000' .. '\uFFFD' || c.isXmlWhitespace() -> position++
                c.isHighSurrogate() && position + 1 < source.length && source[position + 1].isLowSurrogate() -> position += 2
                c in '\uD800' .. '\uDFFF' -> failAt(position, "Unpaired surrogate in XML document")
                else -> failAt(position, "Invalid XML character U+${c.code.toString(16).uppercase().padStart(4, '0')}")
            }
        }
    }

    private fun failAt(offset: Int, message: String): Nothing {
        var currentLine = 1
        var currentColumn = 1
        var previousCarriageReturn = false
        for (index in 0 ..< offset) {
            when (source[index]) {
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
        throw XmlParseException(message, currentLine, currentColumn, offset)
    }

    private fun splitQName(raw: String, role: String, at: XmlPosition, first: Int): QNameParts {
        if (first == 0 || first == raw.length - 1 || raw.indexOf(':', first + 1) >= 0) fail("Invalid $role name '$raw'", at)
        return QNameParts(raw.substring(0, first), raw.substring(first + 1))
    }

    private enum class RootState { None, Inside, Closed }

    private class PendingAttribute(val index: Int, val colon: Int, val position: XmlPosition)

    private class OpenElement(val name: XmlName, val qualifiedName: String, val scope: Map<String, String>)

    private class QNameParts(val prefix: String, val localName: String)

    private class RawName(val text: String) {
        val colon = text.indexOf(':')
        val withoutNamespace = XmlName(text)
        private var resolved = withoutNamespace

        fun withNamespace(namespace: String?): XmlName {
            if (namespace == null) return withoutNamespace
            if (resolved.namespaceUri != namespace) resolved = XmlName(text, namespaceUri = namespace)
            return resolved
        }
    }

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
