package love.yinlin.foundation.parser.xml

import org.intellij.lang.annotations.Language
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestXml {
    @Test
    fun plainAndNormalizedRangesRemainDistinctAcrossNamespaceScopes() {
        val events = readAll("<root xmlns='urn:outer'><item p='plain'/><inner xmlns='urn:inner'><item p='a&amp;b\r\nc'/></inner>text&amp;more\r\n<item p='tail'/></root>")
        val items = events.filterIsInstance<XmlEvent.StartElement>().filter { it.name.localName == "item" }
        assertEquals(["urn:outer", "urn:inner", "urn:outer"], items.map { it.name.namespaceUri })
        assertEquals(["plain", "a&b c", "tail"], items.map { it.attributes.single().value })
        assertEquals("text&more\n", events.filterIsInstance<XmlEvent.Text>().single().text)
        assertEquals(3, items.last().position.line)
    }

    @Test
    fun retainsAttributeOrderWhenResolvingPrefixesDeclaredLater() {
        val start = readAll("<root x:first='one' plain='two' xmlns:x='urn:x' x:third='three'/>").single() as XmlEvent.StartElement
        assertEquals(["x:first", "plain", "xmlns:x", "x:third"], start.attributes.map { it.name.qualifiedName })
        assertEquals(["one", "two", "urn:x", "three"], start.attributes.map { it.value })
        assertEquals("urn:x", start.attributes.last().name.namespaceUri)
    }

    private fun readAll(@Language("XML") source: String, configuration: XmlConfiguration = XmlConfiguration()): List<XmlEvent> {
        val reader = Xml(configuration).reader(source)
        val events: MutableList<XmlEvent> = []

        while (true) {
            val event = reader.next() ?: break
            events += event
        }

        assertNull(reader.next())
        return events
    }

    @Test
    fun readsElementsAttributesTextAndPositions() {
        val source = "<?xml version=\"1.0\"?>\n<!-- comment -->\n<root id=\"a\" empty=''>\n  text &amp; more\n  <child flag=\"1\" />\n  <![CDATA[raw <tag>]]>\n</root>"
        val events = readAll(source)
        assertEquals(7, events.size)

        val root = events[0] as XmlEvent.StartElement
        assertEquals("root", root.name.localName)
        assertFalse(root.empty)
        assertEquals(XmlPosition(source.indexOf("<root"), 3, 1), root.position)
        assertEquals(["id", "empty"], root.attributes.map { it.name.localName })
        assertEquals(["a", ""], root.attributes.map { it.value })

        val firstText = events[1] as XmlEvent.Text
        assertEquals("\n  text & more\n  ", firstText.text)

        val child = events[2] as XmlEvent.StartElement
        assertEquals("child", child.name.localName)
        assertTrue(child.empty)
        assertEquals([XmlAttribute(XmlName("flag"), "1")], child.attributes)

        assertEquals(XmlEvent.Text("\n  ", events[3].position), events[3])
        assertEquals(XmlEvent.CData("raw <tag>", events[4].position), events[4])
        assertEquals(XmlEvent.Text("\n", events[5].position), events[5])
        val rootEnd = events[6] as XmlEvent.EndElement
        assertEquals("root", rootEnd.name.localName)
    }

    @Test
    fun positionsTrackLinesColumnsAndCrlf() {
        val events = readAll("<a>\r\n  <b/>\r\n</a>")
        assertEquals(5, events.size)
        val start = events[0] as XmlEvent.StartElement
        val child = events[2] as XmlEvent.StartElement
        val end = events[4] as XmlEvent.EndElement
        assertEquals(XmlPosition(0, 1, 1), start.position)
        assertEquals(XmlPosition(7, 2, 3), child.position)
        assertEquals(XmlPosition(13, 3, 1), end.position)
        assertEquals(XmlEvent.Text("\n  ", XmlPosition(3, 1, 4)), events[1])
        assertEquals(XmlEvent.Text("\n", XmlPosition(11, 2, 7)), events[3])
        assertTrue(events.none { it is XmlEvent.EndElement && it.name.localName == "b" })
    }

    @Test
    fun resolvesNamespacesAndScopes() {
        val source = "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:x=\"urn:x\" x:attr=\"v\"><g xmlns=\"urn:inner\"><x:item/><plain/></g><after/></svg>"
        val events = readAll(source).filterIsInstance<XmlEvent.StartElement>()
        assertEquals(5, events.size)

        val svg = events[0]
        assertEquals(XmlName("svg", null, "http://www.w3.org/2000/svg"), svg.name)
        assertEquals(3, svg.attributes.size)
        val defaultDeclaration = svg.attributes.first { it.name.localName == "xmlns" }
        assertTrue(defaultDeclaration.isNamespaceDeclaration)
        assertEquals("http://www.w3.org/2000/xmlns/", defaultDeclaration.name.namespaceUri)
        assertEquals("http://www.w3.org/2000/svg", defaultDeclaration.value)
        val prefixDeclaration = svg.attributes.first { it.name.prefix == "xmlns" }
        assertTrue(prefixDeclaration.isNamespaceDeclaration)
        assertEquals("x", prefixDeclaration.name.localName)
        val prefixedAttribute = svg.attributes.first { it.name.prefix == "x" }
        assertFalse(prefixedAttribute.isNamespaceDeclaration)
        assertEquals(XmlName("attr", "x", "urn:x"), prefixedAttribute.name)
        assertEquals("v", prefixedAttribute.value)

        assertEquals(XmlName("g", null, "urn:inner"), events[1].name)
        assertEquals(XmlName("item", "x", "urn:x"), events[2].name)
        assertEquals(XmlName("plain", null, "urn:inner"), events[3].name)
        assertEquals(XmlName("after", null, "http://www.w3.org/2000/svg"), events[4].name)
    }

    @Test
    fun decodesEntitiesAndNumericReferences() {
        val emoji = "\uD83D\uDE00"
        val source = "<r a=\"&lt;&amp;&quot;&apos;&#65;&#x42;&#x1F600;\">&lt;&amp;&#x1F600;</r>"
        val events = readAll(source)
        val start = events[0] as XmlEvent.StartElement
        assertEquals("<&\"'AB$emoji", start.attributes.single().value)
        assertEquals("<&$emoji", (events[1] as XmlEvent.Text).text)
    }

    @Test
    fun normalizesTextLineEndingsAndAttributeWhitespace() {
        val events = readAll("<r a=\"x&#10;y\n\tz\">a\r\nb\rc</r>")
        val start = events[0] as XmlEvent.StartElement
        assertEquals("x\ny  z", start.attributes.single().value)
        assertEquals("a\nb\nc", (events[1] as XmlEvent.Text).text)
    }

    @Test
    fun skipsCommentsProcessingInstructionsAndDoctype() {
        val source = "<?xml version=\"1.0\"?>\n<!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" \"http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd\" [\n<!ENTITY note \"a>b\">\n]>\n<!-- c -->\n<?pi data?>\n<svg/>"
        val events = readAll(source)
        assertEquals(1, events.size)
        val element = events.single() as XmlEvent.StartElement
        assertEquals("svg", element.name.localName)
        assertTrue(element.empty)
        assertNull(events.firstOrNull { it is XmlEvent.EndElement })
    }

    @Test
    fun commentsSplitTextEvents() {
        val events = readAll("<a>x<!-- c -->y</a>")
        assertEquals(4, events.size)
        assertEquals("x", (events[1] as XmlEvent.Text).text)
        assertEquals("y", (events[2] as XmlEvent.Text).text)
    }

    @Test
    fun defaultNamespaceCanBeUndeclaredAndDoesNotApplyToAttributes() {
        val events = readAll("<a xmlns=\"urn:a\" attr=\"v\"><b xmlns=\"\"><c/></b></a>")
        val starts = events.filterIsInstance<XmlEvent.StartElement>()
        assertEquals("urn:a", starts[0].name.namespaceUri)
        val attr = starts[0].attributes.first { !it.isNamespaceDeclaration }
        assertNull(attr.name.namespaceUri)
        assertNull(starts[1].name.namespaceUri)
        assertNull(starts[2].name.namespaceUri)
    }

    @Test
    fun rejectsMalformedDocumentsWithLocations() {
        val invalid = [
            "",
            "   <!-- only comment -->",
            "<a>",
            "<a></b>",
            "<a/><b/>",
            "<a/>text",
            "text<a/>",
            "<a x=\"1\" x=\"2\"/>",
            "<a x=1/>",
            "<a x=\"1\"y=\"2\"/>",
            "<a x=\"<\"/>",
            "<a>&unknown;</a>",
            "<a>&amp</a>",
            "<a>&#0;</a>",
            "<a>&#x110000;</a>",
            "<a>&#xD800;</a>",
            "<a>&#xZZ;</a>",
            "<a>&#x\uFF21;</a>",
            "<a><!-- bad -- comment --></a>",
            "<a><!-- unclosed",
            "<a><![CDATA[x",
            "<a></a",
            "<a x=\"1",
            "<a><p:b/></a>",
            "<a:b:c/>",
            "<a xmlns:p=\"\"/>",
            "<a xmlns:xml=\"urn:wrong\"/>",
            "<a xmlns:xmlns=\"urn:x\"/>",
            "<a><![CDATA[x]]></a><b/>",
        ]

        for (source in invalid) {
            val error = assertFailsWith<XmlParseException>("Expected failure for '$source'") { readAll(source) }
            assertTrue(error.line >= 1 && error.column >= 1 && error.offset >= 0)
            assertTrue(error.message!!.contains("line ${error.line}"))
        }

        val mismatch = assertFailsWith<XmlParseException> { readAll("<a>\n</b>") }
        assertEquals(2, mismatch.line)
        assertEquals(1, mismatch.column)
        assertEquals(4, mismatch.offset)

        val duplicate = assertFailsWith<XmlParseException> { readAll("<a x=\"1\" x=\"2\"/>") }
        assertEquals(1, duplicate.line)
        assertEquals(10, duplicate.column)
        assertEquals(9, duplicate.offset)
    }

    @Test
    fun enforcesDepthAndAttributeLimits() {
        val configuration = XmlConfiguration(maxDepth = 2, maxAttributes = 2)
        assertEquals(3, readAll("<a><b/></a>", configuration).size)
        assertEquals(1, readAll("<a b=\"1\" c=\"2\"/>", configuration).size)

        val deep = assertFailsWith<XmlParseException> { readAll("<a>\n<b>\n<c/></b></a>", configuration) }
        assertEquals(3, deep.line)
        assertEquals(1, deep.column)
        assertEquals(8, deep.offset)

        assertFailsWith<XmlParseException> { readAll("<a b=\"1\" c=\"2\" d=\"3\"/>", configuration) }
        assertFailsWith<IllegalArgumentException> { XmlConfiguration(maxDepth = 0) }
        assertFailsWith<IllegalArgumentException> { XmlConfiguration(maxDepth = 513) }
        assertFailsWith<IllegalArgumentException> { XmlConfiguration(maxAttributes = 0) }
    }

    @Test
    fun readsBytesWithBomAndUnicodeNames() {
        val source = "\uFEFF<根 属性=\"值\">文本</根>".encodeToByteArray()
        val reader = Xml.Default.reader(source)
        val events: MutableList<XmlEvent> = []

        while (true) events += reader.next() ?: break

        assertEquals(3, events.size)
        val start = events[0] as XmlEvent.StartElement
        assertEquals("根", start.name.localName)
        assertEquals("属性", start.attributes.single().name.localName)
        assertEquals("值", start.attributes.single().value)
        assertEquals("文本", (events[1] as XmlEvent.Text).text)
        assertEquals("根", (events[2] as XmlEvent.EndElement).name.localName)
    }

    @Test
    fun validatesXmlDeclarationAndProcessingInstructions() {
        val valid = "<?xml version='1.0' encoding=\"UTF-8\" standalone='yes'?>\n<?pi?>\n<?xml-stylesheet type=\"text/xsl\" href=\"a.xsl\"?>\n<a/>"
        assertEquals(1, readAll(valid).size)

        val invalid = [
            " <?xml version=\"1.0\"?><a/>",
            "<?xml?><a/>",
            "<?xml encoding=\"UTF-8\"?><a/>",
            "<?xml version=\"1.1\"?><a/>",
            "<?xml version=\"1.0\" version=\"1.0\"?><a/>",
            "<?xml version=\"1.0\" encoding=\"1bad\"?><a/>",
            "<?xml version=\"1.0\" standalone=\"maybe\"?><a/>",
            "<?xml version=\"1.0\"?><a/><?xml version=\"1.0\"?>",
            "<?XML version=\"1.0\"?><a/>",
            "<?pi?x?><a/>",
            "<?1pi?><a/>",
        ]

        for (source in invalid) assertFailsWith<XmlParseException>("Expected failure for '$source'") { readAll(source) }

        val misplaced = assertFailsWith<XmlParseException> { readAll(" <?xml version=\"1.0\"?><a/>") }
        assertEquals(1, misplaced.line)
        assertEquals(2, misplaced.column)
        assertEquals(1, misplaced.offset)
    }

    @Test
    fun validatesLiteralCharactersAndCharacterData() {
        val invalid = [
            "<a>\u0000</a>",
            "<a x=\"\u0001\"/>",
            "<a><![CDATA[\u0002]]></a>",
            "<a><!-- \u0003 --></a>",
            "<a>\uD83D</a>",
            "<a>\uDE00</a>",
            "<a>]]></a>",
            "<a>&1x;</a>",
        ]

        for (source in invalid) assertFailsWith<XmlParseException>("Expected failure for '$source'") { readAll(source) }

        assertEquals("\uD83D\uDE00", (readAll("<a>\uD83D\uDE00</a>")[1] as XmlEvent.Text).text)
        assertEquals("]]>", (readAll("<a>]]&gt;</a>")[1] as XmlEvent.Text).text)
    }

    @Test
    fun validatesDoctypeAndReservedNamespaceBindings() {
        val valid = "<?xml version=\"1.0\"?><!DOCTYPE root PUBLIC \"x\" \"y\" [<!ENTITY note \"a>b\">]><root/>"
        assertEquals(1, readAll(valid).size)

        val invalid = [
            "<!DOCTYPEfoo><a/>",
            "<!DOCTYPE><a/>",
            "<!DOCTYPE ><a/>",
            "<!DOCTYPE a><!DOCTYPE a><a/>",
            "<a/><!DOCTYPE a>",
            "<!DOCTYPE a",
            "<a xmlns=\"http://www.w3.org/XML/1998/namespace\"/>",
            "<a xmlns=\"http://www.w3.org/2000/xmlns/\"/>",
            "<a xmlns:p=\"http://www.w3.org/XML/1998/namespace\"/>",
            "<a xmlns:p=\"http://www.w3.org/2000/xmlns/\"/>",
        ]
        for (source in invalid) assertFailsWith<XmlParseException>("Expected failure for '$source'") { readAll(source) }
    }

    @Test
    fun readerExposesDepthAndConfiguration() {
        val reader = Xml.Default.reader("<a><b/></a>")
        assertEquals(0, reader.depth)
        reader.next()
        assertEquals(1, reader.depth)
        reader.next()
        assertEquals(1, reader.depth)
        reader.next()
        assertEquals(0, reader.depth)
        assertNull(reader.next())
    }
}
