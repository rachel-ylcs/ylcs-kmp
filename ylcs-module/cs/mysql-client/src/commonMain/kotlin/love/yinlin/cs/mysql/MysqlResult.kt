package love.yinlin.cs.mysql

enum class MysqlType {
    BOOLEAN, BIT, TINYINT, SMALLINT, MEDIUMINT, INT, BIGINT, FLOAT, DOUBLE, DECIMAL,
    DATE, TIME, DATETIME, TIMESTAMP, YEAR, CHAR, VARCHAR, TEXT, BINARY, VARBINARY,
    BLOB, ENUM, SET, JSON, GEOMETRY, NULL, UNKNOWN,
}

data class MysqlColumn(
    val name: String,
    val type: MysqlType,
    val unsigned: Boolean = false,
) {
    internal val binary: Boolean get() = type in binaryTypes

    private companion object {
        val binaryTypes: Set<MysqlType> = [MysqlType.BIT, MysqlType.BINARY, MysqlType.VARBINARY, MysqlType.BLOB, MysqlType.GEOMETRY]
    }
}

sealed interface MysqlValue {
    data class Text(val value: String) : MysqlValue
    class Binary(val value: ByteArray) : MysqlValue
}

class MysqlRow internal constructor(val columns: List<MysqlColumn>, private val values: List<MysqlValue?>) {
    operator fun get(index: Int): MysqlValue? = values[index]

    operator fun get(name: String): MysqlValue? {
        val index = columns.indexOfFirst { it.name == name }
        require(index >= 0) { "Unknown MySQL result column" }
        return values[index]
    }

    fun text(index: Int): String? = (get(index) as MysqlValue.Text?)?.value
    fun bytes(index: Int): ByteArray? = (get(index) as MysqlValue.Binary?)?.value
}

class MysqlResultSet internal constructor(val columns: List<MysqlColumn>, val rows: List<MysqlRow>) : Iterable<MysqlRow> {
    override fun iterator(): Iterator<MysqlRow> = rows.iterator()
}

data class MysqlExecutionResult(val affectedRows: Long, val lastInsertId: ULong?)
