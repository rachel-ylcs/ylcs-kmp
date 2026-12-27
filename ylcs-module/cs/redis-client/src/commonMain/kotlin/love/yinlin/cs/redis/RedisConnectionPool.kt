package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import kotlinx.coroutines.*
import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.cpuContext
import love.yinlin.coroutines.ioContext
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class RedisConnectionPool(private val options: RedisClientOptions) {
    private class Slot {
        var connection: RedisConnection? = null
    }

    private val selector = SelectorManager(ioContext)
    private val warmup = CoroutineScope(SupervisorJob() + cpuContext)
    private val lock = Mutex()
    private val slots: MutableSet<Slot> = []
    private val idle = ArrayDeque<Slot>()
    private val waiters = ArrayDeque<CompletableDeferred<Unit>>()
    private var closed = false

    suspend fun initialize() {
        use { }

        val reservations = lock.with {
            val missing = (options.minIdleConnections - idle.size).coerceIn(0, options.maxConnections - slots.size)
            List(missing) { reserve() }
        }

        for (slot in reservations) {
            warmup.launch {
                var reusable = false

                try {
                    connect(slot, options.connectTimeout)
                    reusable = true
                }
                catch (error: CancellationException) {
                    throw error
                }
                catch (error: RedisException) {
                    println(error.stackTraceToString())
                }
                finally {
                    Coroutines.wait { release(slot, reusable) }
                }
            }
        }
    }

    suspend fun <T> use(operation: suspend (RedisConnection) -> T): T {
        val start = TimeSource.Monotonic.markNow()
        val slot = acquire()

        return throwClean({
            val connection = slot.connection ?: run {
                val remaining = options.acquireTimeout - start.elapsedNow()
                if (!remaining.isPositive()) throw RedisException.AcquireTimeout()
                val budget = minOf(remaining, options.connectTimeout)
                connect(slot, budget, budget == remaining)
            }
            val result = operation(connection)
            release(slot, reusable = true)
            result
        }) {
            Coroutines.wait { release(slot, reusable = false) }
        }
    }

    private fun reserve(): Slot = Slot().also { slots += it }

    private fun take(): Slot? {
        if (closed) throw RedisException.Closed()
        return idle.removeLastOrNull() ?: if (slots.size < options.maxConnections) reserve() else null
    }

    private suspend fun acquire(): Slot {
        lock.with(::take)?.let { return it }
        var acquired: Slot? = null
        var waiting: CompletableDeferred<Unit>? = null

        return throwClean({
            Coroutines.timeoutOrNull(options.acquireTimeout) {
                while (acquired == null) {
                    val next = lock.with {
                        acquired = take()
                        if (acquired != null) null
                        else {
                            if (waiters.size >= options.maxPendingRequests) throw RedisException.PoolBusy()
                            CompletableDeferred<Unit>().also {
                                waiters.addLast(it)
                                waiting = it
                            }
                        }
                    }
                    next?.await()
                    waiting = null
                }
                checkNotNull(acquired)
            } ?: throw RedisException.AcquireTimeout()
        }) {
            Coroutines.wait {
                acquired?.let { release(it, reusable = it.connection != null) }

                lock.with {
                    waiting?.let { waiters.remove(it) }
                    signalCapacity()
                }
            }
        }
    }

    private suspend fun connect(
        slot: Slot,
        timeout: Duration,
        acquiring: Boolean = false,
    ): RedisConnection = Coroutines.timeoutOrNull(timeout) {
        val connection = RedisConnection.open(selector, options)
        throwClean({
            lock.with {
                if (closed) throw RedisException.Closed()
                slot.connection = connection
            }
        }, connection::close)
        connection.authenticate()
        connection
    } ?: if (acquiring) throw RedisException.AcquireTimeout() else throw RedisException.Connect("Timed out connecting to Redis")

    private suspend fun release(slot: Slot, reusable: Boolean) {
        val retired = lock.with {
            if (closed) return
            if (reusable && slot.connection != null && idle.size < options.maxIdleConnections) {
                idle.addLast(slot)
                signalCapacity()
                null
            }
            else {
                slots.remove(slot)
                signalCapacity()
                slot.connection
            }
        }
        retired?.close()
    }

    private fun signalCapacity() {
        if (idle.isNotEmpty() || slots.size < options.maxConnections) waiters.removeFirstOrNull()?.complete(Unit)
    }

    suspend fun close() = Coroutines.wait {
        val connections = lock.with {
            if (closed) return@wait
            closed = true
            val open = slots.mapNotNull { it.connection }
            slots.clear()
            idle.clear()
            while (waiters.isNotEmpty()) waiters.removeFirst().complete(Unit)
            open
        }
        warmup.cancel()

        cleaning({
            for (connection in connections) connection.close()
        }, selector::close)
    }
}
