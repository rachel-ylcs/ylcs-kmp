package love.yinlin.cs.mysql

import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.Coroutines
import org.intellij.lang.annotations.Language

internal class MysqlTransaction(private val driver: MysqlDriver) : MysqlExecutor() {
    private val mutex = Mutex()
    private var open = true
    private var broken = false

    private suspend fun <T> operation(block: () -> T): T = mutex.with {
        check(open) { "MySQL transaction scope is closed" }
        check(!broken) { "MySQL transaction connection is unavailable" }

        try {
            Coroutines.io { block() }
        } catch (error: Throwable) {
            if (error !is MysqlException.Server) broken = true
            throw error
        }
    }

    override suspend fun run(
        @Language("SQL") sql: String,
        parameters: List<MysqlParameter>,
        mode: MysqlResultMode
    ): MysqlResponse = operation { driver.executeStatement(sql, parameters, mode) }

    internal suspend fun begin(readOnly: Boolean) {
        operation { driver.command(if (readOnly) "START TRANSACTION READ ONLY" else "START TRANSACTION") }
    }

    internal suspend fun finish(commit: Boolean) = mutex.with {
        if (!open) return@with
        if (commit && broken) throw MysqlException.Connection("MySQL transaction connection is unavailable")
        Coroutines.io { driver.command(if (commit) "COMMIT" else "ROLLBACK") }
        open = false
    }
}
