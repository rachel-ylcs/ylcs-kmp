package love.yinlin.cs.service

import io.github.smyrgeorge.sqlx4k.Connection
import io.github.smyrgeorge.sqlx4k.ConnectionPool
import io.github.smyrgeorge.sqlx4k.QueryExecutor
import io.github.smyrgeorge.sqlx4k.mysql.MySQL
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import love.yinlin.cs.APIScope
import love.yinlin.cs.ServerService
import love.yinlin.exception.catchingNull
import love.yinlin.exception.cleaning
import love.yinlin.serialization.to
import org.intellij.lang.annotations.Language
import kotlin.time.Duration.Companion.milliseconds

class MysqlService(scope: APIScope) : ServerService(scope) {
    override val name: String = "mysql"

    @PublishedApi
    internal var client: MySQL? = null

    override val isActive: Boolean get() = client != null

    override suspend fun onStart() {
        (
            val host,
            val port,
            val database = name,
            val username,
            val password,
            val timezone,
            val maxPoolSize,
            val idleTimeout,
            val maxLifetime
        ) = catchingNull { scope.engine.config[name]!!.to() } ?: MysqlConfig()

        val logger = scope.logger

        client = MySQL(
            url = "mysql://$host:$port/$database?timezone=${timezone.urlEncoded}",
            username = username,
            password = password,
            options = ConnectionPool.Options.Builder()
                .maxConnections(maxPoolSize)
                .idleTimeout(idleTimeout.milliseconds)
                .maxLifetime(maxLifetime.milliseconds)
                .build()
        )

        logger.info("Service | Mysql Started.")
    }

    override suspend fun onClose() {
        client?.close()
    }

    @PublishedApi
    internal suspend inline fun <R> withConnection(block: (Connection) -> R): R {
        val connection = client!!.acquire().getOrThrow()
        return cleaning({ block(connection) }) { connection.close() }
    }

    suspend inline fun <R> throwTransaction(crossinline block: suspend (QueryExecutor) -> R): R = client!!.transaction {
        block(this)
    }

    suspend fun throwQuerySQL(@Language("SQL") sql: String, vararg args: Any?): JsonArray = withConnection { connection ->
        connection.throwQuerySQL(sql, *args)
    }

    suspend fun querySQL(@Language("SQL") sql: String, vararg args: Any?): JsonArray? = withConnection { connection ->
        connection.querySQL(sql, *args)
    }

    suspend fun throwQuerySQLSingle(@Language("SQL") sql: String, vararg args: Any?): JsonObject = withConnection { connection ->
        connection.throwQuerySQLSingle(sql, *args)
    }

    suspend fun querySQLSingle(@Language("SQL") sql: String, vararg args: Any?): JsonObject? = withConnection { connection ->
        connection.querySQLSingle(sql, *args)
    }

    suspend fun throwExecuteSQL(@Language("SQL") sql: String, vararg args: Any?) = withConnection { connection ->
        connection.throwExecuteSQL(sql, *args)
    }

    // 更新成功 -> true
    // 更新失败 -> false
    suspend fun updateSQL(@Language("SQL") sql: String, vararg args: Any?): Boolean = withConnection { connection ->
        connection.updateSQL(sql, *args)
    }

    // 删除成功 -> true
    // 删除失败 -> false
    suspend fun deleteSQL(@Language("SQL") sql: String, vararg args: Any?): Boolean = withConnection { connection ->
        connection.deleteSQL(sql, *args)
    }

    // 插入成功 -> true
    // 键重复 -> false
    // 错误 -> throw
    suspend fun throwInsertSQLDuplicateKey(@Language("SQL") sql: String, vararg args: Any?): Boolean = withConnection { connection ->
        connection.throwInsertSQLDuplicateKey(sql, *args)
    }

    suspend fun throwInsertSQLGeneratedKey(@Language("SQL") sql: String, vararg args: Any?): Long = withConnection { connection ->
        connection.throwInsertSQLGeneratedKey(sql, *args)
    }
}
