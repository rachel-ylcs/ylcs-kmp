package love.yinlin.cs.mysql

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.catchingNull
import love.yinlin.serialization.to
import kotlin.coroutines.cancellation.CancellationException

internal abstract class MysqlStatements : MysqlExecutor {
    protected abstract suspend fun run(sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse

    override suspend fun throwQuerySQL(sql: String, vararg arguments: Any?): JsonArray =
        (run(sql, mysqlParameters(arguments), MysqlResultMode.ROWS) as? MysqlResponse.Rows)?.value
            ?: throw MysqlException("MySQL statement did not return rows")

    override suspend fun querySQL(sql: String, vararg arguments: Any?): JsonArray? =
        catchingNull { throwQuerySQL(sql, *arguments) }

    override suspend fun throwQuerySQLSingle(sql: String, vararg arguments: Any?): JsonObject =
        querySingleRow(sql, arguments).value ?: throw MysqlException("MySQL query must return exactly one row")

    override suspend fun querySQLSingle(sql: String, vararg arguments: Any?): JsonObject? =
        catchingNull { throwQuerySQLSingle(sql, *arguments) }

    override suspend fun <T : Any> queryOne(deserializer: DeserializationStrategy<T>, sql: String, vararg arguments: Any?): T? {
        val row = querySingleRow(sql, arguments)
        if (row.count == 0) return null
        return (row.value ?: throw MysqlRowCountException(row.count)).decode(deserializer, 1)
    }

    override suspend fun <T : Any> queryList(deserializer: DeserializationStrategy<T>, sql: String, vararg arguments: Any?): List<T>? {
        val result = mutableListOf<T>()
        var failure: MysqlResultDecodingException? = null
        val mode = MysqlResultMode.EachRow { row ->
            if (failure == null) {
                try {
                    result.add(row.decode(deserializer, result.size + 1))
                } catch (error: MysqlResultDecodingException) {
                    // Finish reading the result before reporting a mapping error to the caller.
                    failure = error
                }
            }
        }
        if (run(sql, mysqlParameters(arguments), mode) != MysqlResponse.RowsConsumed) {
            throw MysqlException("MySQL statement did not return rows")
        }
        failure?.let { throw it }
        return result.takeIf { it.isNotEmpty() }
    }

    override suspend fun throwExecuteSQL(sql: String, vararg arguments: Any?) {
        execute(sql, arguments).requireAffectedRows()
    }

    override suspend fun updateSQL(sql: String, vararg arguments: Any?): Boolean =
        catchingDefault(false) { execute(sql, arguments).affectedRows > 0 }

    override suspend fun deleteSQL(sql: String, vararg arguments: Any?): Boolean = updateSQL(sql, *arguments)

    override suspend fun throwInsertSQLDuplicateKey(sql: String, vararg arguments: Any?): Boolean {
        try {
            execute(sql, arguments).requireAffectedRows()
            return true
        } catch (error: MysqlServerException) {
            if (error.isDuplicateKey) return false
            throw error
        }
    }

    override suspend fun throwInsertSQLGeneratedKey(sql: String, vararg arguments: Any?): Long {
        val result = execute(sql, arguments)
        result.requireAffectedRows()
        val id = result.lastInsertId ?: throw MysqlException("MySQL statement did not return a generated key")
        if (id > Long.MAX_VALUE.toULong()) throw MysqlException("MySQL generated key is out of range")
        return id.toLong()
    }

    private suspend fun execute(sql: String, arguments: Array<out Any?>): MysqlExecutionResult =
        (run(sql, mysqlParameters(arguments), MysqlResultMode.EXECUTION) as? MysqlResponse.Execution)?.result
            ?: throw MysqlException("MySQL statement produced a result set")

    private suspend fun querySingleRow(sql: String, arguments: Array<out Any?>): MysqlResponse.Row =
        run(sql, mysqlParameters(arguments), MysqlResultMode.SINGLE) as? MysqlResponse.Row
            ?: throw MysqlException("MySQL statement did not return rows")

    private fun <T : Any> JsonObject.decode(deserializer: DeserializationStrategy<T>, rowNumber: Int): T {
        try {
            return to(deserializer)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw MysqlResultDecodingException(rowNumber, error)
        }
    }

    private fun MysqlExecutionResult.requireAffectedRows() {
        if (affectedRows <= 0) throw MysqlException("MySQL statement did not affect any rows")
    }
}

fun values(count: Int): String = if (count > 0) buildString {
    append(" VALUES(")
    repeat(count - 1) { append("?, ") }
    append("?) ")
}
else " VALUES() "
