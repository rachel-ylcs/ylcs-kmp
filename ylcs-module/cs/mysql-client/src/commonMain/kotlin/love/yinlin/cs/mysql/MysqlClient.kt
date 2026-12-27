package love.yinlin.cs.mysql

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import love.yinlin.coroutines.Coroutines
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

class MysqlClient private constructor(private val lifecycle: MysqlClientLifecycle) : MysqlExecutor by object : MysqlStatements() {
    override suspend fun run(sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse = lifecycle.pool.withConnection { driver ->
        withContext(mysqlIoDispatcher) { driver.executeStatement(sql, parameters, mode) }
    }
} {
    constructor() : this(MysqlClientLifecycle())

    suspend fun open(config: MysqlConfig) = lifecycle.open(config)

    suspend fun <T> throwTransaction(block: suspend (MysqlExecutor) -> T): T =
        transaction { block(this) }

    suspend fun <T> transaction(readOnly: Boolean = false, block: suspend MysqlExecutor.() -> T): T =
        lifecycle.pool.withConnection { driver ->
            val scope = MysqlTransaction(driver)
            scope.begin(readOnly)
            try {
                val result = scope.block()
                scope.finish(commit = true)
                result
            } catch (error: Throwable) {
                try {
                    Coroutines.wait { scope.finish(commit = false) }
                } catch (rollback: Throwable) {
                    // Throw a connection error so a failed rollback can never put the session back in the pool.
                    val failure = MysqlConnectionException("MySQL transaction could not be rolled back", error)
                    failure.addSuppressed(rollback)
                    throw failure
                }
                throw error
            }
        }

    suspend fun close() = lifecycle.close()

    companion object {
        suspend fun connect(config: MysqlConfig): MysqlClient = MysqlClient().also { it.open(config) }
    }
}

@OptIn(ExperimentalAtomicApi::class)
private class MysqlClientLifecycle {
    private val lock = Mutex()
    private val active = AtomicReference<MysqlConnectionPool?>(null)
    val pool: MysqlConnectionPool get() = active.load() ?: throw MysqlClientClosedException()

    suspend fun open(config: MysqlConfig) = lock.withLock {
        check(active.load() == null) { "MySQL client is already open" }
        val pool = MysqlConnectionPool(config)
        try {
            pool.initialize()
            active.store(pool)
        } catch (error: Throwable) {
            pool.close()
            throw error
        }
    }

    suspend fun close() {
        Coroutines.wait {
            lock.withLock {
                active.exchange(null)?.close()
            }
        }
    }
}

private class MysqlTransaction(private val driver: MysqlDriverConnection) : MysqlStatements() {
    private val mutex = Mutex()
    private var open = true
    private var broken = false

    override suspend fun run(sql: String, parameters: List<MysqlParameter>, mode: MysqlResultMode): MysqlResponse =
        operation { driver.executeStatement(sql, parameters, mode) }

    suspend fun begin(readOnly: Boolean) {
        operation { driver.command(if (readOnly) "START TRANSACTION READ ONLY" else "START TRANSACTION") }
    }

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
