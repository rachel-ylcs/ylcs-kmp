package love.yinlin.cs.mysql

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.nonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

internal class MysqlConnectionPool(private val options: MysqlClientOptions) {
    private class Entry(val driver: MysqlDriverConnection) {
        val created = TimeSource.Monotonic.markNow()
        var returned = created
    }

    private val permits = Channel<Unit>(options.maxConnections, onUndeliveredElement = { returnPermit() })
    private val lock = Mutex()
    private val idle = ArrayDeque<Entry>()
    private var closed = false

    init {
        repeat(options.maxConnections) { returnPermit() }
    }

    private fun returnPermit() {
        val _ = permits.trySend(Unit)
    }

    suspend fun initialize() = withConnection { }

    suspend fun <T> withConnection(block: suspend (MysqlDriverConnection) -> T): T {
        var hasPermit = false
        var entry: Entry? = null
        var healthy = false
        try {
            if (permits.tryReceive().isSuccess) hasPermit = true
            else {
                val acquired = withTimeoutOrNull(options.acquireTimeout) {
                    if (permits.receiveCatching().isClosed) throw MysqlClientClosedException()
                    hasPermit = true
                    true
                }
                if (acquired != true) throw MysqlAcquireTimeoutException()
            }
            entry = checkout()
            currentCoroutineContext().ensureActive()
            return block(entry.driver).also { healthy = true }
        } catch (error: MysqlServerException) {
            healthy = true
            throw error
        } finally {
            try {
                entry?.let { connection -> nonCancellable { release(connection, healthy) } }
            } finally {
                if (hasPermit) returnPermit()
            }
        }
    }

    private suspend fun checkout(): Entry = nonCancellable {
        while (true) {
            val cached = lock.withLock {
                if (closed) throw MysqlClientClosedException()
                idle.removeLastOrNull()
            }
            if (cached == null) break
            if (!expired(cached)) return@nonCancellable cached
            dispose(cached)
        }
        val entry = Entry(openMysqlConnection(options))
        if (lock.withLock { closed }) {
            dispose(entry)
            throw MysqlClientClosedException()
        }
        entry
    }

    private fun expired(entry: Entry): Boolean =
        entry.created.elapsedNow() >= options.maxLifetime || entry.returned.elapsedNow() >= options.idleTimeout

    private suspend fun release(entry: Entry, healthy: Boolean) {
        val retained = lock.withLock {
            if (!healthy || closed || entry.created.elapsedNow() >= options.maxLifetime) false
            else {
                entry.returned = TimeSource.Monotonic.markNow()
                idle.addLast(entry)
                true
            }
        }
        if (!retained) dispose(entry)
    }

    private suspend fun dispose(entry: Entry) = withContext(mysqlIoDispatcher) { entry.driver.close() }

    suspend fun close() = nonCancellable {
        val entries = lock.withLock {
            if (closed) return@nonCancellable
            closed = true
            permits.close()
            idle.toList().also { idle.clear() }
        }
        for (entry in entries) dispose(entry)
    }
}
