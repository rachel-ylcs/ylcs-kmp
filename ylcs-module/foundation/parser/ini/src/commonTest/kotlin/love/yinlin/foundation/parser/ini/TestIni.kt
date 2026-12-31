package love.yinlin.foundation.parser.ini

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestIni {
    @Test
    fun sourceRangesHandleMixedLineEndingsAndUnicodeWhitespace() {
        val source = "\uFEFF\u2003[ database ]\r\n\u2003port\u2003 : \u20035432\rpath=/data:dir\nlast="
        val document = Ini.parse(source)
        assertEquals("5432", document["database", "port"])
        assertEquals("/data:dir", document["database", "path"])
        assertEquals("", document["database", "last"])
        val error = assertFailsWith<IniParseException> { Ini.parse("[database]\r\n  good=1\r  broken") }
        assertEquals(3, error.line)
        assertEquals(3, error.column)
    }

    @Test
    fun duplicateKeysPreserveTheirOrderAcrossSectionSizes() {
        val source = buildString {
            append("[section]\n")
            repeat(12) { append("key$it=$it\n") }
            append("key1=updated\nkey11=last\n")
        }
        val section = checkNotNull(Ini.parse(source).section("section"))
        assertEquals((0 ..< 12).map { "key$it" }, section.properties.map { it.key })
        assertEquals("updated", section["key1"])
        assertEquals("last", section["key11"])
    }

    @Test
    fun parsesSectionsGlobalEntriesCommentsAndValues() {
        val source = "\uFEFF; BOM 注释\r\n# 另一条注释\r\nname = demo\r\nempty =\r\nurl : http://example.com/a=b\r\n[server]\r\nhost=localhost\r\nport : 8080\r\n[ 空节 ]\r\nflag = true\r\n"
        val document = Ini.parse(source)
        assertEquals(3, document.sections.size)
        val global = document.global!!
        assertNull(global.name)
        assertEquals([IniProperty("name", "demo"), IniProperty("empty", ""), IniProperty("url", "http://example.com/a=b")], global.properties)
        assertEquals("localhost", document["server", "host"])
        assertEquals("8080", document.section("server")!!["port"])
        assertEquals("true", document["空节"]?.get("flag"))
        assertNull(document["server", "missing"])
        assertEquals(1, document.sections[2].size)
        assertTrue(document.sections[2].isNotEmpty)
        assertEquals(["flag"], document.sections[2].keys)
        assertEquals(mapOf("host" to "localhost", "port" to "8080"), document.properties("server"))
    }

    @Test
    fun duplicateKeyPolicies() {
        val source = "[s]\na=1\na=2\n"
        assertEquals("2", Ini.parse(source)["s", "a"])
        val first = Ini(IniConfiguration(duplicateKeys = IniDuplicateKeyPolicy.FirstWins)).parse(source)
        assertEquals("1", first["s", "a"])
        assertEquals(["a"], first.section("s")!!.keys.map { it })
        val error = assertFailsWith<IniParseException> { Ini(IniConfiguration(duplicateKeys = IniDuplicateKeyPolicy.Reject)).parse(source) }
        assertEquals(3, error.line)
        assertEquals(1, error.column)
        assertEquals(8, error.offset)
    }

    @Test
    fun duplicateSectionPolicies() {
        val source = "[a]\nx=1\n[a]\ny=2\n"
        val merged = Ini.parse(source)
        assertEquals(1, merged.sections.size)
        assertEquals([IniProperty("x", "1"), IniProperty("y", "2")], merged["a"]!!.properties)
        val error = assertFailsWith<IniParseException> {
            Ini(IniConfiguration(duplicateSections = IniDuplicateSectionPolicy.Reject)).parse(source)
        }
        assertEquals(3, error.line)
        assertEquals(1, error.column)
        assertEquals(8, error.offset)
    }

    @Test
    fun rejectsInvalidSyntaxWithLocations() {
        val noSeparator = assertFailsWith<IniParseException> { Ini.parse("[s]\nnovalue") }
        assertEquals(2, noSeparator.line)
        assertEquals(1, noSeparator.column)
        assertEquals(4, noSeparator.offset)

        val emptyKey = assertFailsWith<IniParseException> { Ini.parse("[s]\n=1") }
        assertEquals(2, emptyKey.line)
        assertEquals(1, emptyKey.column)
        assertEquals(4, emptyKey.offset)

        val emptySection = assertFailsWith<IniParseException> { Ini.parse("[]") }
        assertEquals(1, emptySection.line)
        assertEquals(2, emptySection.column)
        assertEquals(1, emptySection.offset)

        val unterminated = assertFailsWith<IniParseException> { Ini.parse("[abc") }
        assertEquals(1, unterminated.line)
        assertEquals(1, unterminated.column)

        val trailing = assertFailsWith<IniParseException> { Ini.parse("[a] x") }
        assertEquals(1, trailing.line)
        assertEquals(5, trailing.column)
        assertEquals(4, trailing.offset)

        val global = assertFailsWith<IniParseException> {
            Ini(IniConfiguration(allowGlobalEntries = false)).parse("key=value")
        }
        assertEquals(1, global.line)
        assertEquals(1, global.column)
        assertEquals(0, global.offset)
    }

    @Test
    fun writerOutputsGlobalSectionsAndRoundTrips() {
        val document = ini {
            "name" with "demo"
            "enabled" with true
            "empty" with ""
            section("server") {
                "host" with "localhost"
                "port" with 8080
                "motd" with "hello # world = ok:"
            }
            section("empty")
        }
        val encoded = Ini.encodeToString(document)
        assertEquals("name=demo\nenabled=true\nempty=\n[server]\nhost=localhost\nport=8080\nmotd=hello # world = ok:\n[empty]\n", encoded)
        assertEquals(Ini.parse(encoded), document)
        assertEquals("", Ini.encodeToString(IniDocument([])))
    }

    @Test
    fun writerRejectsValuesThatCannotRoundTrip() {
        assertFailsWith<IllegalArgumentException> { Ini.encodeToString(IniDocument([IniSection("a", [IniProperty("bad=key", "v")])])) }
        assertFailsWith<IllegalArgumentException> { Ini.encodeToString(IniDocument([IniSection("a", [IniProperty("#key", "v")])])) }
        assertFailsWith<IllegalArgumentException> { Ini.encodeToString(IniDocument([IniSection("a", [IniProperty("[key", "v")])])) }
        assertFailsWith<IllegalArgumentException> { Ini.encodeToString(IniDocument([IniSection("a", [IniProperty("key", " v")])])) }
        assertFailsWith<IllegalArgumentException> { Ini.encodeToString(IniDocument([IniSection("a", [IniProperty("key", "v\n2")])])) }
        assertFailsWith<IllegalArgumentException> { Ini.encodeToString(IniDocument([IniSection("bad]", [])])) }
    }

    @Test
    fun dslMergesSectionsAndSnapshotsState() {
        lateinit var builder: IniBuilder
        val document = ini {
            builder = this
            "root" with "1"
            section("a") { "x" with "1" }
            section("a") { "y" with "2" }
        }
        builder.section("a") { "late" with "3" }
        builder.globalContent["late"] = "4"
        assertEquals(2, document.sections.size)
        assertEquals([IniProperty("root", "1")], document.global!!.properties)
        assertEquals([IniProperty("x", "1"), IniProperty("y", "2")], document["a"]!!.properties)
        assertEquals("1", document["a", "x"])
        assertEquals(document, Ini.parse(Ini.encodeToString(document)))
        val serialized = IniDocument.Serializer.encode(document)
        assertEquals(document, IniDocument.Serializer.decode(serialized))
        assertTrue(document.isNotEmpty)
        assertEquals(["root"], document.global!!.toMap().keys.map { it })
    }

    @Test
    fun enforcesDocumentUniquenessInvariants() {
        assertFailsWith<IllegalArgumentException> {
            IniSection("a", [IniProperty("k", "1"), IniProperty("k", "2")])
        }
        assertFailsWith<IllegalArgumentException> {
            IniDocument([IniSection("a", []), IniSection("a", [])])
        }
    }
}
