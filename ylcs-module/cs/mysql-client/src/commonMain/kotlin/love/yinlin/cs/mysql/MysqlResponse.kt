package love.yinlin.cs.mysql

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

internal sealed interface MysqlResultMode {
    data object EXECUTION : MysqlResultMode
    data object ROWS : MysqlResultMode
    data object SINGLE : MysqlResultMode
    class EachRow(val consume: (JsonObject) -> Unit) : MysqlResultMode
}

internal data class MysqlExecutionResult(val affectedRows: Long, val lastInsertId: ULong?)

internal sealed interface MysqlResponse {
    data class Execution(val result: MysqlExecutionResult) : MysqlResponse
    data class Rows(val value: JsonArray) : MysqlResponse
    data class Row(val value: JsonObject?, val count: Int) : MysqlResponse
    data object RowsConsumed : MysqlResponse
}

internal inline fun readMysqlRows(
    mode: MysqlResultMode,
    maxRows: Int,
    columns: List<MysqlColumn>,
    next: () -> Boolean,
    read: (Int, MysqlColumn) -> JsonElement,
): MysqlResponse {
    val rows = when (mode) {
        MysqlResultMode.EXECUTION, MysqlResultMode.ROWS -> mutableListOf<JsonObject>()
        else -> null
    }
    var first: JsonObject? = null
    var layout: MysqlRowLayout? = null
    var useLayout = false
    var count = 0
    while (next()) {
        if (count == maxRows) throw MysqlResultLimitException()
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
            // Duplicate labels can discard overwritten values immediately in the map.
            if (count == 0 && mode != MysqlResultMode.SINGLE) useLayout = mapped.size == columns.size
            mapped
        }
        if (mode is MysqlResultMode.EachRow) mode.consume(row)
        else if (rows != null) rows.add(row)
        else if (count == 0) first = row
        count++
    }
    return when {
        mode is MysqlResultMode.EachRow -> MysqlResponse.RowsConsumed
        rows != null -> MysqlResponse.Rows(JsonArray(rows))
        else -> MysqlResponse.Row(first.takeIf { count == 1 }, count)
    }
}
