@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
package love.yinlin.cs.mysql

import kotlinx.benchmark.*
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class MysqlAlgorithmBenchmark {
    @Serializable
    data class Record(val id: Int, val enabled: Boolean, val name: String, val created: LocalDateTime)

    @Param("1", "128")
    var rows: Int = 1

    private val serializer = Record.serializer()
    private val decoder = MysqlRowDecoder.forResult(serializer)
    private val columns: List<MysqlRowDecoder.Column> = [
        decoder.column("id", MysqlType.BIGINT),
        decoder.column("enabled", MysqlType.TINYINT),
        decoder.column("name", MysqlType.VARCHAR),
        decoder.column("created", MysqlType.DATETIME),
    ]
    private val date = LocalDateTime(2026, 9, 5, 13, 2, 51)
    private val dateText = "2026-09-05 13:02:51"
    private val flag = JsonPrimitive(1)

    private fun cell(row: Int, column: Int, conversion: MysqlRowDecoder.Column) = when (column) {
        0 -> conversion.number(JsonPrimitive(row.toLong()))
        1 -> conversion.number(flag)
        2 -> conversion.text("sample")
        else -> conversion.text(dateText)
    }

    @Benchmark
    open fun mixedParameters(): MysqlParameters = [42, 12.5, true, "sample", null, date, ULong.MAX_VALUE]

    @Benchmark
    open fun decodeScalarRows(): List<Record> {
        val result = MysqlRowDecoder.TypedRows(serializer)
        val mode = MysqlResultMode.EachRow(decoder, result) { error("Expected scalar row") }
        var row = -1
        MysqlRowDecoder.read(mode, rows, columns, next = { ++row < rows }) { index, column -> cell(row, index, column) }
        return result.result()
    }

    @Benchmark
    open fun decodeThroughJsonRows(): List<Record> {
        val result = ArrayList<Record>(rows)
        val mode = MysqlResultMode.EachRow(decoder) {
            result.add(MysqlRowDecoder.decode(it, serializer, result.size + 1))
        }
        var row = -1
        MysqlRowDecoder.read(mode, rows, columns, next = { ++row < rows }) { index, column -> cell(row, index, column) }
        return result
    }
}
