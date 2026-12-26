package love.yinlin.cs.mysql

import kotlinx.coroutines.nonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MysqlClient private constructor(private val pool: MysqlConnectionPool) : MysqlExecutor {
    override suspend fun query(sql: String, vararg arguments: Any?): MysqlResultSet =
        request(sql, arguments).requireRows()

    override suspend fun execute(sql: String, vararg arguments: Any?): MysqlExecutionResult {
        if (arguments.isEmpty()) return pool.withConnection { driver -> withContext(mysqlIoDispatcher) { driver.command(sql) } }
        return request(sql, arguments).requireExecution()
    }

    suspend fun <T> transaction(readOnly: Boolean = false, block: suspend MysqlExecutor.() -> T): T =
        pool.withConnection { driver ->
            val scope = MysqlTransaction(driver)
            scope.execute(if (readOnly) "START TRANSACTION READ ONLY" else "START TRANSACTION")
            try {
                val result = scope.block()
                scope.finish(commit = true)
                result
            } catch (error: Throwable) {
                try {
                    nonCancellable { scope.finish(commit = false) }
                } catch (rollback: Throwable) {
                    // Throw a connection error so a failed rollback can never put the session back in the pool.
                    val failure = MysqlConnectionException("MySQL transaction could not be rolled back", error)
                    failure.addSuppressed(rollback)
                    throw failure
                }
                throw error
            }
        }

    suspend fun close() = pool.close()

    private suspend fun request(sql: String, arguments: Array<out Any?>): MysqlResponse {
        val parameters = mysqlParameters(arguments)
        return pool.withConnection { driver -> withContext(mysqlIoDispatcher) { driver.run(sql, parameters) } }
    }

    companion object {
        suspend fun connect(options: MysqlClientOptions): MysqlClient {
            val pool = MysqlConnectionPool(options)
            try {
                pool.initialize()
                return MysqlClient(pool)
            } catch (error: Throwable) {
                pool.close()
                throw error
            }
        }
    }
}

private class MysqlTransaction(private val driver: MysqlDriverConnection) : MysqlExecutor {
    private val mutex = Mutex()
    private var open = true
    private var broken = false

    override suspend fun query(sql: String, vararg arguments: Any?): MysqlResultSet =
        request(sql, mysqlParameters(arguments)).requireRows()

    override suspend fun execute(sql: String, vararg arguments: Any?): MysqlExecutionResult {
        if (arguments.isEmpty()) return operation { driver.command(sql) }
        return request(sql, mysqlParameters(arguments)).requireExecution()
    }

    private suspend fun request(sql: String, arguments: List<MysqlParameter>): MysqlResponse =
        operation { driver.run(sql, arguments) }

    private suspend fun <T> operation(block: () -> T): T = mutex.withLock {
        check(open) { "MySQL transaction scope is closed" }
        check(!broken) { "MySQL transaction connection is unavailable" }
        try {
            withContext(mysqlIoDispatcher) { block() }
        } catch (error: Throwable) {
            if (error !is MysqlServerException) broken = true
            throw error
        }
    }

    suspend fun finish(commit: Boolean) = mutex.withLock {
        if (!open) return@withLock
        if (commit && broken) throw MysqlConnectionException("MySQL transaction connection is unavailable")
        withContext(mysqlIoDispatcher) { driver.command(if (commit) "COMMIT" else "ROLLBACK") }
        open = false
    }
}

private fun MysqlResponse.requireRows(): MysqlResultSet = resultSet ?: throw MysqlException("MySQL statement did not return rows")

private fun MysqlResponse.requireExecution(): MysqlExecutionResult {
    if (resultSet != null) throw MysqlException("MySQL statement produced a result set")
    return execution
}
