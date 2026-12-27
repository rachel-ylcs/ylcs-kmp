package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class MysqlParametersTest {
    @Test
    fun distinguishesNoArgumentsFromOneNull() {
        val empty: MysqlParameters = []
        val nullable: MysqlParameters = [null]
        assertSame(MysqlParameters.Empty, empty)
        assertEquals([MysqlParameter.Null], nullable.parameters)
    }

    @Test
    fun convertsMixedArgumentsInOrder() {
        val bytes = byteArrayOf(0, -1)
        val args: MysqlParameters = [1, 2.0, "abc", null, bytes, ULong.MAX_VALUE, true, '茶', 1.25f]
        val expected: List<MysqlParameter> = [
            MysqlParameter.Signed(1),
            MysqlParameter.Floating(2.0),
            MysqlParameter.Text("abc".encodeToByteArray()),
            MysqlParameter.Null,
            MysqlParameter.Binary(bytes),
            MysqlParameter.Unsigned(ULong.MAX_VALUE),
            MysqlParameter.Signed(1),
            MysqlParameter.Text("茶".encodeToByteArray()),
            MysqlParameter.Floating(1.25),
        ]
        assertEquals(expected, args.parameters)
    }

    @Test
    fun convertsTemporalAndJsonArgumentsToText() {
        val args: MysqlParameters = [
            LocalDate(2026, 12, 17),
            LocalDateTime.parse("2026-09-05T13:02:51.123456"),
            buildJsonObject { put("count", 1) },
            JsonNull,
            null,
        ]
        val expected: List<MysqlParameter> = [
            MysqlParameter.Text("2026-12-17".encodeToByteArray()),
            MysqlParameter.Text("2026-09-05 13:02:51".encodeToByteArray()),
            MysqlParameter.Text("""{"count":1}""".encodeToByteArray()),
            MysqlParameter.Text("null".encodeToByteArray()),
            MysqlParameter.Null,
        ]
        assertEquals(expected, args.parameters)
    }

    @Test
    fun rejectsUnsupportedArguments() {
        assertFailsWith<IllegalArgumentException> { MysqlParameters.of(Any()) }
        assertFailsWith<IllegalArgumentException> { MysqlParameters.of(1, Any()) }
    }
}
