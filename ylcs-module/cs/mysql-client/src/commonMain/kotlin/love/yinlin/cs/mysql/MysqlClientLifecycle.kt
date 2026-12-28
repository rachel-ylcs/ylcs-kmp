package love.yinlin.cs.mysql

import love.yinlin.concurrent.Mutex
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.throwClean

internal class MysqlClientLifecycle {
    private val lock = Mutex()
    private val active = atomic<MysqlConnectionPool?>(null)
    val isActive: Boolean get() = active.value != null
    val pool: MysqlConnectionPool get() = active.value ?: throw MysqlException.ClientClosed()

    suspend fun open(config: MysqlConfig) = lock.with {
        check(active.value == null) { "MySQL client is already open" }
        val pool = MysqlConnectionPool(config)
        throwClean({
            pool.initialize()
            active.value = pool
        }) {
            pool.close()
        }
    }

    suspend fun close() {
        Coroutines.wait {
            lock.with {
                active.exchange(null)?.close()
            }
        }
    }
}
