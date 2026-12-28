package love.yinlin.cs.mysql

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.catchingNull
import love.yinlin.serialization.jsonArray
import org.intellij.lang.annotations.Language

abstract class MysqlExecutor internal constructor() {
    internal abstract suspend fun run(
        @Language("SQL") sql: String,
        parameters: List<MysqlParameter>,
        mode: MysqlResultMode
    ): MysqlResponse

    private suspend fun readRow(
        @Language("SQL") sql: String,
        args: MysqlParameters,
        decoder: MysqlRowDecoder,
    ): MysqlResponse.SingleRow {
        val mode = if (decoder === MysqlRowDecoder.Raw) MysqlResultMode.Single.Raw else MysqlResultMode.Single(decoder)
        return when (val response = run(sql, args.parameters, mode)) {
            is MysqlResponse.SingleRow -> response
            MysqlResponse.NoRows -> throw MysqlException.EmptyResult()
            MysqlResponse.MultipleRows -> throw MysqlException.RowCount(2)
            else -> throw MysqlException.Driver("MySQL statement did not return rows")
        }
    }

    private suspend inline fun readRows(
        @Language("SQL") sql: String,
        args: MysqlParameters,
        mode: () -> MysqlResultMode.EachRow,
    ) {
        if (run(sql, args.parameters, mode()) != MysqlResponse.RowsConsumed) {
            throw MysqlException.Driver("MySQL statement did not return rows")
        }
    }

    @PublishedApi
    internal suspend fun <T> queryRow(
        deserializer: DeserializationStrategy<T>,
        @Language("SQL") sql: String,
        args: MysqlParameters
    ): T {
        return when (val row = readRow(sql, args, MysqlRowDecoder.forResult(deserializer))) {
            is MysqlResponse.Row -> MysqlRowDecoder.decode(row.value, deserializer, 1)
            is MysqlResponse.ScalarRow -> MysqlRowDecoder.decode(row.value, deserializer, 1)
        }
    }

    @PublishedApi
    internal suspend fun <T> queryRows(
        deserializer: DeserializationStrategy<T>,
        @Language("SQL") sql: String,
        args: MysqlParameters
    ): List<T> {
        val rows = MysqlRowDecoder.TypedRows(deserializer)
        readRows(sql, args) { MysqlResultMode.EachRow(MysqlRowDecoder.forResult(deserializer), rows, rows::add) }
        return rows.result()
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

    suspend fun queryJson(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): JsonArray = jsonArray {
        readRows(sql, args) { MysqlResultMode.EachRow(MysqlRowDecoder.Raw) { add(it) } }
    }

    suspend inline fun <reified T> queryOne(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): T = queryRow(serializer<T>(), sql, args)

    suspend fun queryOneJson(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): JsonObject = (readRow(sql, args, MysqlRowDecoder.Raw) as MysqlResponse.Row).value

    suspend inline fun <reified T> queryNull(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): List<T> = catchingNull { queryRows(serializer<T>(), sql, args) } ?: []

    suspend fun queryJsonNull(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): JsonArray = catchingNull { queryJson(sql, args) } ?: jsonArray { }

    suspend inline fun <reified T> queryOneNull(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): T? = catchingNull { queryRow(serializer<T>(), sql, args) }

    suspend fun queryOneJsonNull(
        @Language("SQL") sql: String,
        args: MysqlParameters = MysqlParameters.Empty
    ): JsonObject? = catchingNull { queryOneJson(sql, args) }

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
