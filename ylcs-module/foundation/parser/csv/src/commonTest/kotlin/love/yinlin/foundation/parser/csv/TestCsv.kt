package love.yinlin.foundation.parser.csv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TestCsv {
    @Test
    fun quotedRangesPreserveNewlinesAndCursorAfterEscapedQuotes() {
        val reader = CsvReader("plain,\"a\r\nb\rc\n\"\"d\"\r\nlast,")
        assertEquals(listOf("plain", "a\r\nb\rc\n\"d"), reader.read()?.fields)
        assertEquals(listOf("last", ""), reader.read()?.fields)
        assertEquals(null, reader.read())
        val invalid = CsvReader("a,\"b\r\nc\"x")
        val error = assertFailsWith<CsvParseException> { invalid.read() }
        assertEquals(2, error.line)
        assertEquals(3, error.column)
        assertEquals(8, error.offset)
    }

    @Test
    fun parsesQuotesNewlinesAndEmptyFields() {
        val source = "\uFEFFname,note,empty\r\n\"a,b\",\"line1\nline2\",\r\n\"say \"\"hi\"\"\",plain,\"\"\r\n"
        val document = Csv.parse(source)
        assertEquals(["name", "note", "empty"], document.header)
        assertEquals(2, document.records.size)
        assertEquals(CsvRecord(["a,b", "line1\nline2", ""]), document.records[0])
        assertEquals(CsvRecord(["say \"hi\"", "plain", ""]), document.records[1])
        assertEquals(3, document.columns)
    }

    @Test
    fun skipsBlankLinesAndCommentsWithCustomDialect() {
        val config = CsvConfiguration(delimiter = ';', quote = '\'', comment = '#', hasHeader = false)
        val csv = Csv(config)
        val document = csv.parse("# comment\n\n1;'two;three'\n\n'four''s';5\n")
        assertEquals(null, document.header)
        assertEquals([CsvRecord(["1", "two;three"]), CsvRecord(["four's", "5"])], document.records)
    }

    @Test
    fun blankLinesAreSkippedButQuotedEmptyRecordIsKept() {
        val document = Csv(CsvConfiguration(hasHeader = false)).parse("\n\n\"\"\n\n")
        assertNull(document.header)
        assertEquals([CsvRecord([""])], document.records)
        assertEquals("\"\"\n", Csv.encodeToString(document))
    }

    @Test
    fun withoutHeaderEnforcesFirstRecordWidthAndFlexibleDisablesIt() {
        val csv = Csv(CsvConfiguration(hasHeader = false))
        assertEquals([CsvRecord(["a", "b"]), CsvRecord(["c", "d"])], csv.parse("a,b\nc,d").records)
        assertFailsWith<CsvParseException> { csv.parse("a,b\nc\nd,e") }

        val flexible = Csv(CsvConfiguration(hasHeader = false, flexible = true))
        assertEquals(3, flexible.parse("a,b\nc\nd,e,f").records.size)
    }

    @Test
    fun parsesUtf8BytesAndReportsSourceLocations() {
        val document = Csv.parse("城市,名称\n杭州,茶舍".encodeToByteArray())
        assertEquals(["城市", "名称"], document.header)
        assertEquals(["杭州", "茶舍"], document.records.single().fields)

        val unterminated = assertFailsWith<CsvParseException> { Csv.parse("a,b\n\"x") }
        assertEquals(2, unterminated.line)
        assertEquals(1, unterminated.column)
        assertEquals(4, unterminated.offset)

        val afterQuote = assertFailsWith<CsvParseException> { Csv.parse("a,b\n\"x\"y,z") }
        assertEquals(2, afterQuote.line)
        assertEquals(4, afterQuote.column)
        assertEquals(7, afterQuote.offset)

        val width = assertFailsWith<CsvParseException> { Csv.parse("a,b\nc\nd,e") }
        assertEquals(2, width.line)
        assertEquals(1, width.column)
        assertEquals(4, width.offset)
        assertTrue(width.message!!.contains("expected 2"))
    }

    @Test
    fun rejectsInvalidConfiguration() {
        assertFailsWith<IllegalArgumentException> { CsvConfiguration(delimiter = '"') }
        assertFailsWith<IllegalArgumentException> { CsvConfiguration(comment = ',') }
        assertFailsWith<IllegalArgumentException> { CsvConfiguration(lineEnding = "\n\n") }
    }

    @Test
    fun readerStreamsRecordsOneByOne() {
        val reader = CsvReader("\"a\nb\",c\nd,e", CsvConfiguration(hasHeader = false))
        assertEquals(CsvRecord(["a\nb", "c"]), reader.read())
        assertEquals(CsvRecord(["d", "e"]), reader.read())
        assertNull(reader.read())
        assertNull(reader.read())
    }

    @Test
    fun writesEscapedFieldsAndRoundTrips() {
        val document = csv {
            header("name", "note")
            row("a,b", "line1\nline2")
            row("say \"hi\"", "")
        }
        val encoded = Csv.encodeToString(document)
        assertEquals("name,note\n\"a,b\",\"line1\nline2\"\n\"say \"\"hi\"\"\",\n", encoded)
        assertEquals(document, Csv.parse(encoded))
    }

    @Test
    fun quotesCommentStartsAndSingleEmptyField() {
        val config = CsvConfiguration(comment = '#', hasHeader = false, flexible = true, lineEnding = "\r\n")
        val csv = Csv(config)
        val document = CsvDocument(null, [CsvRecord(["#not-comment", ""]), CsvRecord([""])])
        assertEquals("\"#not-comment\",\r\n\"\"\r\n", csv.encodeToString(document))
        assertEquals(document, csv.parse(csv.encodeToString(document)))
    }

    @Test
    fun dslSnapshotsAndDocumentAccessors() {
        lateinit var builder: CsvBuilder
        val document = csv {
            builder = this
            header("a", "b")
            row("1", "2")
        }
        builder.row("late", "row")
        assertEquals(1, document.size)
        assertEquals(2, document.columns)
        assertEquals("1", document[0][0])
        assertIs<CsvDocument>(document)
        val copy = CsvDocument(document.header, document.records)
        assertEquals(document, copy)
        assertEquals(document.hashCode(), copy.hashCode())
        val serialized = CsvDocument.Serializer.encode(document)
        assertEquals(document, CsvDocument.Serializer.decode(serialized))
    }
}
