package love.yinlin.foundation.parser.properties

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestProperties {
    @Test
    fun latin1PreservesHighBytesInPropertyValues() {
        val bytes = "value=".encodeToByteArray() + ByteArray(128) { (it + 128).toByte() }
        val expected = buildString(128) { repeat(128) { append((it + 128).toChar()) } }
        assertEquals(expected, Properties.parse(bytes)["value"])
    }

    @Test
    fun plainAndContinuedLinesShareDuplicatePolicyAndOffsets() {
        val source = "\uFEFFkey=first\r\nkey=second\\\r\n  part\rbare\nempty:"
        assertEquals("secondpart", Properties.parse(source)["key"])
        assertEquals("", Properties.parse(source)["bare"])
        val first = Properties(PropertiesConfiguration(duplicateKeys = PropertiesDuplicateKeyPolicy.FirstWins))
        assertEquals("first", first.parse(source)["key"])
        val strict = Properties(PropertiesConfiguration(duplicateKeys = PropertiesDuplicateKeyPolicy.Reject))
        val error = assertFailsWith<PropertiesParseException> { strict.parse(source) }
        assertEquals(2, error.line)
        assertEquals(11, error.offset)
    }

    @Test
    fun parsesSeparatorsCommentsBareKeysAndEmptyValues() {
        val source = "\uFEFF# comment\r\n! second comment\r\nkey = value\r\nempty =\r\nbare\r\ncolon: value2\r\nspace value3\r\n"
        val document = Properties.parse(source)
        val expected = linkedMapOf(
            "key" to "value",
            "empty" to "",
            "bare" to "",
            "colon" to "value2",
            "space" to "value3",
        )
        assertEquals(expected, document.toMap())
        assertEquals(["key", "empty", "bare", "colon", "space"], document.keys.toList())
        assertEquals("value", document["key"])
        assertNull(document["missing"])
        assertTrue(document.isNotEmpty())
        assertEquals(5, document.size)
    }

    @Test
    fun handlesEscapesAndUnicodeEscapes() {
        val source = """
            escaped\ key = a\ b\ c
            tab = a\tb
            newline = a\nb
            cr = a\rb
            ff = a\fb
            backslash = a\\b
            unicode = \u4e2d\u6587
            special\=\:\#\! = value:with=stuff
            value\ hash = #not comment ! still value
        """.trimIndent()
        val document = Properties.parse(source)
        assertEquals("a b c", document["escaped key"])
        assertEquals("a\tb", document["tab"])
        assertEquals("a\nb", document["newline"])
        assertEquals("a\rb", document["cr"])
        assertEquals("a\u000Cb", document["ff"])
        assertEquals("a\\b", document["backslash"])
        assertEquals("中文", document["unicode"])
        assertEquals("value:with=stuff", document["special=:#!"])
        assertEquals("#not comment ! still value", document["value hash"])
    }

    @Test
    fun joinsContinuationLinesAndPreservesEscapedBackslashes() {
        val source = "long = hello \\\n    world \\\n  again\npath = C:\\\\\nnext = value\n"
        val document = Properties.parse(source)
        assertEquals("hello world again", document["long"])
        assertEquals("C:\\", document["path"])
        assertEquals("value", document["next"])
        assertEquals(["long", "path", "next"], document.keys.toList())
    }

    @Test
    fun reportsEscapeErrorsWithSourceLocations() {
        val incompleteUnicode = assertFailsWith<PropertiesParseException> { Properties.parse("a=1\nbad = \\u12") }
        assertEquals(2, incompleteUnicode.line)
        assertEquals(7, incompleteUnicode.column)
        assertEquals(10, incompleteUnicode.offset)

        val invalidUnicode = assertFailsWith<PropertiesParseException> { Properties.parse("bad=\\u12G4") }
        assertEquals(1, invalidUnicode.line)
        assertEquals(9, invalidUnicode.column)
        assertEquals(8, invalidUnicode.offset)
        assertTrue(invalidUnicode.message!!.contains("unicode"))

        val dangling = assertFailsWith<PropertiesParseException> { Properties.parse("key=abc\\") }
        assertEquals(1, dangling.line)
        assertEquals(8, dangling.column)
        assertEquals(7, dangling.offset)
    }

    @Test
    fun duplicateKeyPolicies() {
        val source = "a=1\na=2\n"
        assertEquals("2", Properties.parse(source)["a"])
        assertEquals(["a"], Properties.parse(source).keys.toList())
        val first = Properties(PropertiesConfiguration(duplicateKeys = PropertiesDuplicateKeyPolicy.FirstWins)).parse(source)
        assertEquals("1", first["a"])
        val error = assertFailsWith<PropertiesParseException> {
            Properties(PropertiesConfiguration(duplicateKeys = PropertiesDuplicateKeyPolicy.Reject)).parse(source)
        }
        assertEquals(2, error.line)
        assertEquals(1, error.column)
        assertEquals(4, error.offset)
    }

    @Test
    fun decodesByteInputUsingConfiguredEncoding() {
        val latin1 = byteArrayOf('k'.code.toByte(), '='.code.toByte(), 0xE9.toByte())
        assertEquals("é", Properties.parse(latin1)["k"])

        val utf8 = "name=茶".encodeToByteArray()
        assertEquals("茶", Properties(PropertiesConfiguration(encoding = PropertiesEncoding.UTF_8)).parse(utf8)["name"])
        assertEquals("è\u008C¶", Properties.parse(utf8)["name"])
    }

    @Test
    fun writesEscapedUnicodeAndRoundTrips() {
        val document = properties {
            "name" with "demo"
            "中文" with "茶舍"
            "leading" with "  a b"
            "special" with "a=b:c#!\\"
            "empty" with ""
        }
        val encoded = Properties.encodeToString(document)
        assertEquals(
            "name=demo\n\\u4e2d\\u6587=\\u8336\\u820d\nleading=\\ \\ a b\nspecial=a=b:c#!\\\\\nempty=\n",
            encoded,
        )
        assertEquals(document, Properties.parse(encoded))
    }

    @Test
    fun writerRoundTripsAwkwardKeysAndValues() {
        val document = properties {
            "a b" with "#not-comment"
            "a=b" with "!value"
            "a:b" with "  leading  trailing  "
            "#k" with "\t"
            "!k" with "\u0001\u007f"
            " " with "value with spaces"
        }
        val encoded = Properties.encodeToString(document)
        assertEquals(document, Properties.parse(encoded))
        assertEquals("", Properties.encodeToString(PropertiesDocument(emptyMap())))
    }

    @Test
    fun dslMergesSnapshotsAndSerializes() {
        lateinit var builder: PropertiesBuilder
        val first = properties {
            builder = this
            "a" with 1
            "b" with true
        }
        builder.content["late"] = "ignored"
        assertEquals(2, first.size)
        assertEquals("1", first["a"])
        assertEquals("true", first["b"])
        assertNull(first["late"])

        val merged = properties {
            merge(first)
            "c" with "3"
        }
        assertEquals("1", merged["a"])
        assertEquals("3", merged["c"])
        assertEquals(merged, merged.toMap().let { PropertiesDocument(it) })
        val serialized = PropertiesDocument.Serializer.encode(merged)
        assertEquals(merged, PropertiesDocument.Serializer.decode(serialized))
    }
}
