package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import love.yinlin.platform.Platform
import love.yinlin.platform.platform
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
            if (platform == Platform.WebJs) MysqlParameter.Signed(2) else MysqlParameter.Floating(2.0),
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
    fun preservesNumericRangeAndPrecision() {
        val args: MysqlParameters = [Int.MAX_VALUE, 2147483648.0, Long.MAX_VALUE, -0.0, Double.POSITIVE_INFINITY]
        val expected: List<MysqlParameter> = [
            MysqlParameter.Signed(Int.MAX_VALUE.toLong()),
            MysqlParameter.Floating(2147483648.0),
            MysqlParameter.Signed(Long.MAX_VALUE),
            MysqlParameter.Floating(-0.0),
            MysqlParameter.Floating(Double.POSITIVE_INFINITY),
        ]
        assertEquals(expected, args.parameters)
        assertEquals(Long.MIN_VALUE, (args.parameters[3] as MysqlParameter.Floating).value.toRawBits())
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
