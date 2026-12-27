package love.yinlin.cs.mysql

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import kotlin.time.TimeSource

internal class MysqlConnectionPool(private val options: MysqlConfig) {
    private class Entry(val driver: MysqlDriver) {
        val created = TimeSource.Monotonic.markNow()
        var returned = created
    }

    private val permits = Channel<Unit>(options.maxPoolSize, onUndeliveredElement = { returnPermit() })
    private val lock = Mutex()
    private val idle = ArrayDeque<Entry>()
    private var closed = false

    init {
        repeat(options.maxPoolSize) { returnPermit() }
    }

    private fun returnPermit() {
        val _ = permits.trySend(Unit)
    }

    suspend fun initialize() = withConnection { }

    suspend fun <T> withConnection(block: suspend (MysqlDriver) -> T): T {
        var hasPermit = false
        var entry: Entry? = null
        var healthy = false
        try {
            if (permits.tryReceive().isSuccess) hasPermit = true
            else {
                val acquired = Coroutines.timeoutOrNull(options.acquireTimeout) {
                    if (permits.receiveCatching().isClosed) throw MysqlException.ClientClosed()
                    hasPermit = true
                    true
                }
                if (acquired != true) throw MysqlException.AcquireTimeout()
            }
            entry = checkout()
            currentCoroutineContext().ensureActive()
            return block(entry.driver).also { healthy = true }
        }
        catch (error: MysqlException.Server) {
            healthy = true
            throw error
        }
        finally {
            cleaning({
                entry?.let { connection ->
                    Coroutines.wait { release(connection, healthy) }
                }
            }) {
                if (hasPermit) returnPermit()
            }
        }
    }

    private suspend fun checkout(): Entry = Coroutines.wait {
        while (true) {
            val cached = lock.with {
                if (closed) throw MysqlException.ClientClosed()
                idle.removeLastOrNull()
            }
            if (cached == null) break
            if (!expired(cached)) return@wait cached
            dispose(cached)
        }
        val entry = Entry(Coroutines.io { MysqlDriver(options) })
        if (lock.with { closed }) {
            dispose(entry)
            throw MysqlException.ClientClosed()
        }
        entry
    }

    private fun expired(entry: Entry): Boolean = entry.created.elapsedNow() >= options.maxLifetime || entry.returned.elapsedNow() >= options.idleTimeout

    private suspend fun release(entry: Entry, healthy: Boolean) {
        val retained = lock.with {
            if (!healthy || closed || entry.created.elapsedNow() >= options.maxLifetime) false
            else {
                entry.returned = TimeSource.Monotonic.markNow()
                idle.addLast(entry)
                true
            }
        }
        if (!retained) dispose(entry)
    }

    private suspend fun dispose(entry: Entry) = Coroutines.io { entry.driver.close() }

    suspend fun close() = Coroutines.wait {
        val entries = lock.with {
            if (closed) return@wait
            closed = true
            permits.close()
            idle.toList().also { idle.clear() }
        }

        for (entry in entries) dispose(entry)
    }
}
