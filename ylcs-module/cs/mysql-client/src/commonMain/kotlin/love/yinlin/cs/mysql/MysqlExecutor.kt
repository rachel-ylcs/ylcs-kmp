package love.yinlin.cs.mysql

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer

interface MysqlExecutor {
    suspend fun throwQuerySQL(sql: String, vararg arguments: Any?): JsonArray
    suspend fun querySQL(sql: String, vararg arguments: Any?): JsonArray?
    suspend fun throwQuerySQLSingle(sql: String, vararg arguments: Any?): JsonObject
    suspend fun querySQLSingle(sql: String, vararg arguments: Any?): JsonObject?

    suspend fun <T : Any> queryOne(deserializer: DeserializationStrategy<T>, sql: String, vararg arguments: Any?): T?

    suspend fun <T : Any> throwQueryOne(deserializer: DeserializationStrategy<T>, sql: String, vararg arguments: Any?): T =
        queryOne(deserializer, sql, *arguments) ?: throw MysqlEmptyResultException()

    suspend fun <T : Any> queryList(deserializer: DeserializationStrategy<T>, sql: String, vararg arguments: Any?): List<T>?

    suspend fun <T : Any> throwQueryList(deserializer: DeserializationStrategy<T>, sql: String, vararg arguments: Any?): List<T> = queryList(deserializer, sql, *arguments) ?: throw MysqlEmptyResultException()

    suspend fun throwExecuteSQL(sql: String, vararg arguments: Any?)
    suspend fun updateSQL(sql: String, vararg arguments: Any?): Boolean
    suspend fun deleteSQL(sql: String, vararg arguments: Any?): Boolean
    suspend fun throwInsertSQLDuplicateKey(sql: String, vararg arguments: Any?): Boolean
    suspend fun throwInsertSQLGeneratedKey(sql: String, vararg arguments: Any?): Long
}

suspend inline fun <reified T : Any> MysqlExecutor.queryOne(sql: String, vararg arguments: Any?): T? =
    queryOne(serializer<T>(), sql, *arguments)

suspend inline fun <reified T : Any> MysqlExecutor.throwQueryOne(sql: String, vararg arguments: Any?): T =
    throwQueryOne(serializer<T>(), sql, *arguments)

suspend inline fun <reified T : Any> MysqlExecutor.queryList(sql: String, vararg arguments: Any?): List<T>? =
    queryList(serializer<T>(), sql, *arguments)

suspend inline fun <reified T : Any> MysqlExecutor.throwQueryList(sql: String, vararg arguments: Any?): List<T> =
    throwQueryList(serializer<T>(), sql, *arguments)
