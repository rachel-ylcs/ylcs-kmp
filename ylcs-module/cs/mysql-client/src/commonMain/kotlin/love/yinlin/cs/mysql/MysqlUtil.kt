package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlin.time.Duration

fun values(count: Int): String = if (count > 0) buildString(16) {
    append(" VALUES(")
    repeat(count - 1) { append("?, ") }
    append("?) ")
}
else " VALUES() "

internal fun Duration.mysqlSeconds(): Int = ((this.inWholeNanoseconds.coerceAtLeast(1) - 1) / 1_000_000_000L + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

private val mysqlJsonTrue = JsonPrimitive(true)
private val mysqlJsonFalse = JsonPrimitive(false)

internal fun mysqlJsonBoolean(value: Boolean): JsonPrimitive = if (value) mysqlJsonTrue else mysqlJsonFalse

internal fun mysqlJsonUnsigned(value: ULong): JsonPrimitive =
    if (value <= Long.MAX_VALUE.toULong()) JsonPrimitive(value.toLong()) else JsonUnquotedLiteral(value.toString())

internal fun mysqlJsonBytes(value: ByteArray, size: Int = value.size): JsonPrimitive =
    JsonPrimitive(value.toHexString(endIndex = size, format = HexFormat.UpperCase))

internal inline fun mysqlJsonRow(columns: List<MysqlColumn>, read: (Int, MysqlColumn) -> JsonElement): JsonObject {
    val values = LinkedHashMap<String, JsonElement>(columns.size + columns.size / 3 + 1)
    for (index in columns.indices) {
        val column = columns[index]
        values[column.name] = read(index, column)
    }
    return JsonObject(values)
}

internal inline fun readMysqlRows(
    mode: MysqlResultMode,
    maxRows: Int,
    columns: List<MysqlColumn>,
    next: () -> Boolean,
    read: (Int, MysqlColumn) -> JsonElement,
): MysqlResponse {
    if (mode == MysqlResultMode.EXECUTION) return MysqlResponse.RowsConsumed

    var first: JsonObject? = null
    var layout: MysqlRowLayout? = null
    var useLayout = false
    var count = 0

    while (next()) {
        if (mode == MysqlResultMode.SINGLE && count == 1) return MysqlResponse.MultipleRows

        if (count == maxRows) throw MysqlException.ResultLimit()

        val row = if (useLayout) {
            val indexed = layout ?: MysqlRowLayout(columns).also { layout = it }

            if (columns.size <= 4) {
                var a: JsonElement = JsonNull
                var b: JsonElement = JsonNull
                var c: JsonElement = JsonNull
                var d: JsonElement = JsonNull

                for (index in columns.indices) {
                    val value = read(index, columns[index])
                    when (index) {
                        0 -> a = value
                        1 -> b = value
                        2 -> c = value
                        else -> d = value
                    }
                }

                indexed.json(a, b, c, d)
            }
            else indexed.json(Array(columns.size) { read(it, columns[it]) })
        }
        else {
            val mapped = mysqlJsonRow(columns, read)
            if (count == 0 && mode != MysqlResultMode.SINGLE) useLayout = mapped.size == columns.size
            mapped
        }

        if (mode is MysqlResultMode.EachRow) mode.consume(row)
        else first = row

        count++
    }

    return when {
        mode is MysqlResultMode.EachRow -> MysqlResponse.RowsConsumed
        else -> MysqlResponse.Row(first)
    }
}
