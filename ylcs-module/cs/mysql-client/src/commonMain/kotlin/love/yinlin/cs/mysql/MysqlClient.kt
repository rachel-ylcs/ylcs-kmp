package love.yinlin.cs.mysql

import love.yinlin.coroutines.Coroutines
import org.intellij.lang.annotations.Language

class MysqlClient : MysqlExecutor() {
    private val lifecycle = MysqlClientLifecycle()

    val isActive: Boolean get() = lifecycle.isActive

    suspend fun open(config: MysqlConfig) = lifecycle.open(config)

    suspend fun close() = lifecycle.close()

    suspend fun <T> transaction(readOnly: Boolean = false, block: suspend MysqlExecutor.() -> T): T = lifecycle.pool.withConnection { driver ->
        val scope = MysqlTransaction(driver)
        scope.begin(readOnly)

        try {
            val result = scope.block()
            scope.finish(commit = true)
            result
        }
        catch (error: Throwable) {
            try {
                Coroutines.wait { scope.finish(commit = false) }
            }
            catch (rollback: Throwable) {
                val failure = MysqlException.Connection("MySQL transaction could not be rolled back", error)
                failure.addSuppressed(rollback)
                throw failure
            }
            throw error
        }
    }

    override suspend fun run(
        @Language("SQL") sql: String,
        parameters: List<MysqlParameter>,
        mode: MysqlResultMode
    ): MysqlResponse {
        val pool = lifecycle.pool
        return Coroutines.io { pool.withConnection { driver -> driver.executeStatement(sql, parameters, mode) } }
    }
}
