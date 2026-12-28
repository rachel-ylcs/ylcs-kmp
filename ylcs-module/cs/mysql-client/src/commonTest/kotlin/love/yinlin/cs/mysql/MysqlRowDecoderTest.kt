package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class MysqlRowDecoderTest {
    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private data class Row(
        @SerialName("enabled") @JsonNames("enabled_alias") val flag: Boolean?,
        val count: Int,
        val text: String,
        val created: LocalDateTime?,
    )

    @Serializable
    private data class Flag(val flag: Boolean)

    @Serializable
    private data class Count(val count: Int)

    @Serializable
    private data class Scalar(@SerialName("n") val count: Int, val label: String?, val visible: Boolean = true)

    @Serializable
    private data class Measurement(
        val created: LocalDateTime?,
        val date: LocalDate,
        val time: LocalTime,
        val ratio: Float,
        val total: Double?,
    )

    @Test
    fun bindsSourceSpecificConversionBeforeUsingTheTargetDefault() {
        val target = MysqlResultConversions.Target(
            conversion = MysqlResultConversions.Conversion.STRING,
            bySource = mapOf(MysqlType.INT to MysqlResultConversions.Conversion.BOOLEAN),
        )
        assertEquals(JsonPrimitive(true), MysqlResultConversions.number(JsonPrimitive(1), target.bind(MysqlType.INT)))
        assertEquals(JsonPrimitive("1"), MysqlResultConversions.number(JsonPrimitive(1), target.bind(MysqlType.BIGINT)))
    }

    @Test
    fun bindsConversionsToColumnLabels() {
        val decoder = MysqlRowDecoder.forResult(Row.serializer().descriptor)
        val enabled = decoder.column("enabled_alias", MysqlType.BIGINT)
        val count = decoder.column("count", MysqlType.BIT)
        val text = decoder.column("text", MysqlType.BIGINT)
        val created = decoder.column("created", MysqlType.DATETIME)

        val row = buildJsonObject {
            put(enabled.name, enabled.number(JsonPrimitive(1L)))
            put(count.name, count.boolean(false))
            put(text.name, text.number(JsonPrimitive(42L)))
            put(created.name, created.text("2026-09-05 13:02:51"))
        }

        val decoded = MysqlRowDecoder.decode(row, Row.serializer(), 1)
        assertEquals(Row(true, 0, "42", LocalDateTime(2026, 9, 5, 13, 2, 51)), decoded)

        val raw = MysqlRowDecoder.forResult(JsonObject.serializer().descriptor)
        assertEquals(JsonPrimitive(1L), raw.column("enabled_alias", MysqlType.BIGINT).number(JsonPrimitive(1L)))
        assertEquals(JsonPrimitive("2026-09-05 13:02:51"), raw.column("created", MysqlType.DATETIME).text("2026-09-05 13:02:51"))
    }

    @Test
    fun preservesNullAndLetsTheJsonDecoderHandleAliasOrder() {
        val decoder = MysqlRowDecoder.forResult(Row.serializer().descriptor)
        val row = buildJsonObject {
            put("enabled_alias", decoder.column("enabled_alias", MysqlType.VARCHAR).text("1"))
            put("enabled", decoder.column("enabled", MysqlType.INT).number(JsonNull))
            put("count", 42L)
            put("text", "unchanged")
            put("created", JsonNull)
        }
        assertEquals(Row(null, 42, "unchanged", null), MysqlRowDecoder.decode(row, Row.serializer(), 1))
    }

    @Test
    fun rejectsOutOfRangeIntegersAndNonBinaryFlags() {
        val count = MysqlRowDecoder.forResult(Count.serializer().descriptor).column("count", MysqlType.BIGINT)
        val flag = MysqlRowDecoder.forResult(Flag.serializer().descriptor).column("flag", MysqlType.INT)
        val badCount = buildJsonObject { put("count", count.number(JsonPrimitive(Int.MAX_VALUE.toLong() + 1))) }
        val badFlag = buildJsonObject { put("flag", flag.number(JsonPrimitive(2))) }
        assertEquals(2, assertFailsWith<MysqlException.ResultDecoding> {
            MysqlRowDecoder.decode(badCount, Count.serializer(), 2)
        }.rowNumber)
        assertFailsWith<MysqlException.ResultDecoding> {
            MysqlRowDecoder.decode(badFlag, Flag.serializer(), 1)
        }
    }

    @Test
    fun singleRowStopsAtTheSecondCursorAdvance() {
        val decoder = MysqlRowDecoder.forResult(Count.serializer())
        val column = decoder.column("count", MysqlType.INT)
        var visited = 0
        var valuesRead = 0
        val response = MysqlRowDecoder.read(MysqlResultMode.Single(decoder), 1, [column], next = { ++visited <= 3 }) { _, _ ->
            valuesRead++
            JsonPrimitive(1)
        }
        assertEquals(MysqlResponse.MultipleRows, response)
        assertEquals(2, visited)
        assertEquals(1, valuesRead)
    }

    @Test
    fun decodesDatesTimesAndFloatingPointFromSingleAndMultipleRows() {
        val serializer = Measurement.serializer()
        val decoder = MysqlRowDecoder.forResult(serializer)
        val columns: List<MysqlRowDecoder.Column> = [
            decoder.column("created", MysqlType.DATETIME), decoder.column("date", MysqlType.DATE),
            decoder.column("time", MysqlType.TIME), decoder.column("ratio", MysqlType.FLOAT),
            decoder.column("total", MysqlType.DOUBLE),
        ]
        val expected = Measurement(LocalDateTime(2026, 9, 5, 13, 2, 51), LocalDate(2026, 9, 5), LocalTime(13, 2, 51), 1.25f, null)
        val values: List<JsonPrimitive> = [
            JsonPrimitive("2026-09-05 13:02:51"), JsonPrimitive("2026-09-05"),
            JsonPrimitive("13:02:51"), JsonPrimitive(1.25f), JsonNull,
        ]

        var visited = 0
        val single = MysqlRowDecoder.read(MysqlResultMode.Single(decoder), 1, columns, next = { ++visited == 1 }) { index, column ->
            if (index < 3) column.text(values[index].content) else values[index]
        }
        assertEquals(expected, MysqlRowDecoder.decode(assertIs<MysqlResponse.ScalarRow>(single).value, serializer, 1))

        val rows = MysqlRowDecoder.TypedRows(serializer)
        val mode = MysqlResultMode.EachRow(decoder, rows) { error("Expected scalar decoding") }
        visited = 0
        MysqlRowDecoder.read(mode, 2, columns, next = { ++visited <= 2 }) { index, column ->
            when {
                index == 0 && visited == 2 -> JsonNull
                index == 4 && visited == 2 -> JsonPrimitive(2.5)
                index < 3 -> column.text(values[index].content)
                else -> values[index]
            }
        }
        assertEquals<List<Measurement>>([expected, expected.copy(created = null, total = 2.5)], rows.result())
    }

    @Test
    fun reusesLayoutAndKeepsTheLastDuplicateValue() {
        val rows: MutableList<JsonObject> = []
        val mode = MysqlResultMode.EachRow(MysqlRowDecoder.Raw) { rows.add(it) }
        val columns = List(5) { MysqlRowDecoder.Raw.column(if (it == 4) "0" else it.toString(), MysqlType.INT) }
        var visited = 0
        MysqlRowDecoder.read(mode, 2, columns, next = { ++visited <= 2 }) { index, _ -> JsonPrimitive(10 * visited + index) }
        assertEquals(2, rows.size)
        assertEquals<List<String>>(["0", "1", "2", "3"], rows[0].keys.toList())
        assertEquals(rows[0].keys.toList(), rows[1].keys.toList())
        assertEquals(JsonPrimitive(14), rows[0]["0"])
        assertEquals(JsonPrimitive(24), rows[1]["0"])
    }

    @Test
    fun decodesScalarRowsWithTheSameDefaultsAndNullsAsJson() {
        val serializer = Scalar.serializer()
        val decoder = MysqlRowDecoder.forResult(serializer)
        assertSame(decoder, MysqlRowDecoder.forResult(serializer))
        val columns: List<MysqlRowDecoder.Column> = [
            decoder.column("label", MysqlType.VARCHAR),
            decoder.column("unused", MysqlType.BIGINT),
            decoder.column("n", MysqlType.BIGINT),
        ]
        assertNotNull(decoder.scalarRows(columns))
        val typed = MysqlRowDecoder.TypedRows(serializer)
        val mode = MysqlResultMode.EachRow(decoder, typed) { error("Expected scalar decoding") }
        var visited = 0
        MysqlRowDecoder.read(mode, 2, columns, next = { ++visited <= 2 }) { index, _ ->
            when (index) {
                0 -> if (visited == 1) JsonPrimitive("x") else JsonNull
                1 -> JsonPrimitive(42)
                else -> JsonPrimitive(visited.toLong())
            }
        }
        assertEquals<List<Scalar>>([Scalar(1, "x"), Scalar(2, null)], typed.result())

        assertNull(decoder.scalarRows(columns + columns.last()))
        assertNull(MysqlRowDecoder.forResult(Row.serializer()).scalarRows(columns))
    }
}
