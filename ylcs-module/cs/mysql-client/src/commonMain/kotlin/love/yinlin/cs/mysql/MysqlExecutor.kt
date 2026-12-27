package love.yinlin.cs.mysql

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.catchingNull
import love.yinlin.exception.throwing
import love.yinlin.serialization.to
import org.intellij.lang.annotations.Language

abstract class MysqlExecutor internal constructor() {
    internal abstract suspend fun run(
        @Language("SQL") sql: String,
        parameters: List<MysqlParameter>,
        mode: MysqlResultMode
    ): MysqlResponse

    private fun <T> JsonObject.decode(deserializer: DeserializationStrategy<T>, rowNumber: Int): T = throwing({ MysqlException.ResultDecoding(rowNumber, it) }) {
        to(deserializer)
    }

    @PublishedApi
    internal suspend fun <T> queryRow(
        deserializer: DeserializationStrategy<T>,
        @Language("SQL") sql: String,
        args: MysqlParameters
    ): T = when (val response = run(sql, args.parameters, MysqlResultMode.SINGLE)) {
        is MysqlResponse.Row -> (response.value ?: throw MysqlException.EmptyResult()).decode(deserializer, 1)
        MysqlResponse.MultipleRows -> throw MysqlException.RowCount(2)
        else -> throw MysqlException.Driver("MySQL statement did not return rows")
    }

    @PublishedApi
    internal suspend fun <T> queryRows(
        deserializer: DeserializationStrategy<T>,
        @Language("SQL") sql: String,
        args: MysqlParameters
    ): List<T> {
        val result: MutableList<T> = []
        var failure: MysqlException.ResultDecoding? = null

        val mode = MysqlResultMode.EachRow { row ->
            if (failure == null) {
                try {
                    result.add(row.decode(deserializer, result.size + 1))
                }
                catch (error: MysqlException.ResultDecoding) {
                    failure = error
                }
            }
        }

        if (run(sql, args.parameters, mode) != MysqlResponse.RowsConsumed) throw MysqlException.Driver("MySQL statement did not return rows")

        failure?.let { throw it }

        return result
    }

    private suspend fun executeStatement(@Language("SQL") sql: String, args: MysqlParameters): MysqlExecutionResult {
        val execution = run(sql, args.parameters, MysqlResultMode.EXECUTION) as? MysqlResponse.Execution
        return execution?.result ?: throw MysqlException.Driver("MySQL statement produced a result set")
    }

    private fun MysqlExecutionResult.requireAffectedRows(): Long {
        if (affectedRows <= 0) throw MysqlException.Driver("MySQL statement did not affect any rows")
        return affectedRows
    }

    suspend inline fun <reified T> query(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): List<T> = queryRows(serializer<T>(), sql, args)

    suspend inline fun <reified T> queryOne(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): T = queryRow(serializer<T>(), sql, args)

    suspend inline fun <reified T> queryNull(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): List<T> = catchingNull { queryRows(serializer<T>(), sql, args) } ?: []

    suspend inline fun <reified T> queryOneNull(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): T? = catchingNull { queryRow(serializer<T>(), sql, args) }

    suspend fun executeAffect(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): Long = executeStatement(sql, args).requireAffectedRows()

    suspend fun execute(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): Boolean = catchingDefault(false) { executeStatement(sql, args).affectedRows > 0 }

    suspend fun insertDuplicate(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): Boolean {
        try {
            executeStatement(sql, args).requireAffectedRows()
            return true
        }
        catch (error: MysqlException.Server) {
            if (error.isDuplicateKey) return false
            throw error
        }
    }

    suspend fun insertGenerated(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): ULong {
        val result = executeStatement(sql, args)
        result.requireAffectedRows()
        return result.lastInsertId ?: throw MysqlException.Driver("MySQL statement did not return a generated key")
    }
}
