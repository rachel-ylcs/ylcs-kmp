package love.yinlin.cs.mysql

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import love.yinlin.serialization.parseJson
import love.yinlin.time.StandardFormatter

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

    fun textToJson(value: String): JsonElement = when (type) {
        MysqlType.DECIMAL -> JsonUnquotedLiteral(value)
        MysqlType.DATETIME, MysqlType.TIMESTAMP -> JsonPrimitive(StandardFormatter.DateTime.format(LocalDateTime.parse(value.replace(' ', 'T'))))
        MysqlType.JSON -> value.parseJson
        else -> JsonPrimitive(value)
    }
}
