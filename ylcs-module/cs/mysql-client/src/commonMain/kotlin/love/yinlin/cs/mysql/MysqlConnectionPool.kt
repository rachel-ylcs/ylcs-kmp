package love.yinlin.cs.mysql

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.concurrent.Lock
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class MysqlConnectionPool(private val options: MysqlConfig) {
    private class Entry(val driver: MysqlDriver, lifetime: Duration) {
        val expiresAt = TimeSource.Monotonic.markNow() + lifetime
        var idleUntil = expiresAt
    }

    private val permits = Channel<Unit>(options.maxPoolSize, onUndeliveredElement = { returnPermit() })
    private val lock = Lock()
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
                    if (!recycle(connection, healthy)) {
                        Coroutines.wait { dispose(connection) }
                    }
                }
            }) {
                if (hasPermit) returnPermit()
            }
        }
    }

    private suspend fun checkout(): Entry {
        while (true) {
            val cached = lock.synchronized {
                if (closed) throw MysqlException.ClientClosed()
                idle.removeLastOrNull()
            }
            if (cached == null) break
            if (TimeSource.Monotonic.markNow() < cached.idleUntil) return cached
            Coroutines.wait { dispose(cached) }
        }

        return Coroutines.wait {
            val entry = Entry(Coroutines.io { MysqlDriver(options) }, options.maxLifetime)
            if (!lock.synchronized { closed }) return@wait entry
            dispose(entry)
            throw MysqlException.ClientClosed()
        }
    }

    private fun recycle(entry: Entry, healthy: Boolean): Boolean = lock.synchronized {
        val now = TimeSource.Monotonic.markNow()
        if (!healthy || closed || now >= entry.expiresAt) return@synchronized false
        entry.idleUntil = minOf(now + options.idleTimeout, entry.expiresAt)
        idle.addLast(entry)
        true
    }

    private suspend fun dispose(entry: Entry) = Coroutines.io { entry.driver.close() }

    suspend fun close() = Coroutines.wait {
        val entries = lock.synchronized {
            if (closed) return@wait
            closed = true
            permits.close()
            idle.toList().also { idle.clear() }
        }

        for (entry in entries) dispose(entry)
    }
}
