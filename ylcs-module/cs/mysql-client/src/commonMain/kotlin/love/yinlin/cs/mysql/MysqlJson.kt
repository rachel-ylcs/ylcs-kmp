package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import love.yinlin.serialization.parseJson
import love.yinlin.time.StandardFormatter

internal enum class MysqlType {
    BOOLEAN, BIT, TINYINT, SMALLINT, MEDIUMINT, INT, BIGINT, FLOAT, DOUBLE, DECIMAL,
    DATE, TIME, DATETIME, TIMESTAMP, YEAR, CHAR, VARCHAR, TEXT, BINARY, VARBINARY,
    BLOB, ENUM, SET, JSON, GEOMETRY, NULL, UNKNOWN,
}

internal enum class MysqlColumnKind {
    BOOLEAN, INTEGER, UNSIGNED_BIGINT, FLOAT, DOUBLE, BIT, BYTES, TEXT,
}

internal class MysqlColumn(val name: String, private val type: MysqlType, val unsigned: Boolean) {
    val kind = when (type) {
        MysqlType.BOOLEAN -> MysqlColumnKind.BOOLEAN
        MysqlType.TINYINT, MysqlType.SMALLINT, MysqlType.MEDIUMINT, MysqlType.INT, MysqlType.YEAR -> MysqlColumnKind.INTEGER
        MysqlType.BIGINT -> if (unsigned) MysqlColumnKind.UNSIGNED_BIGINT else MysqlColumnKind.INTEGER
        MysqlType.FLOAT -> MysqlColumnKind.FLOAT
        MysqlType.DOUBLE -> MysqlColumnKind.DOUBLE
        MysqlType.BIT -> MysqlColumnKind.BIT
        MysqlType.BINARY, MysqlType.VARBINARY, MysqlType.BLOB, MysqlType.GEOMETRY -> MysqlColumnKind.BYTES
        else -> MysqlColumnKind.TEXT
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun textToJson(value: String): JsonElement = when (type) {
        MysqlType.DECIMAL -> JsonUnquotedLiteral(value)
        MysqlType.DATETIME, MysqlType.TIMESTAMP -> JsonPrimitive(StandardFormatter.DateTime.format(LocalDateTime.parse(value.replace(' ', 'T'))))
        MysqlType.JSON -> value.parseJson
        else -> JsonPrimitive(value)
    }
}

private val mysqlJsonTrue = JsonPrimitive(true)
private val mysqlJsonFalse = JsonPrimitive(false)

internal fun mysqlJsonBoolean(value: Boolean): JsonPrimitive = if (value) mysqlJsonTrue else mysqlJsonFalse

@OptIn(ExperimentalSerializationApi::class)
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
