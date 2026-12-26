package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import io.ktor.utils.io.ioDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.nonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.TimeSource

internal class RedisConnectionPool(private val options: RedisClientOptions) {
    private class Slot {
        var connection: RedisConnection? = null
    }

    private val selector = SelectorManager(ioDispatcher())
    private val warmup = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val slots = mutableSetOf<Slot>()
    private val idle = ArrayDeque<Slot>()
    private val waiters = ArrayDeque<CompletableDeferred<Unit>>()
    private var closed = false

    suspend fun initialize() {
        use { }
        val reservations = lock.withLock {
            val missing = (options.minIdleConnections - idle.size).coerceIn(0, options.maxConnections - slots.size)
            List(missing) { reserve() }
        }
        for (slot in reservations) {
            warmup.launch {
                var reusable = false
                try {
                    connect(slot, options.connectTimeout)
                    reusable = true
                } catch (error: CancellationException) {
                    throw error
                } catch (_: RedisException) {
                    // A subsequent acquisition can open a replacement connection on demand.
                } finally {
                    nonCancellable { release(slot, reusable) }
                }
            }
        }
    }

    suspend fun <T> use(operation: suspend (RedisConnection) -> T): T {
        val start = TimeSource.Monotonic.markNow()
        val slot = acquire()
        try {
            val connection = slot.connection ?: run {
                val remaining = options.acquireTimeout - start.elapsedNow()
                if (!remaining.isPositive()) throw RedisAcquireTimeoutException()
                val budget = minOf(remaining, options.connectTimeout)
                connect(slot, budget, budget == remaining)
            }
            val result = operation(connection)
            release(slot, reusable = true)
            return result
        } catch (error: Throwable) {
            nonCancellable { release(slot, reusable = false) }
            throw error
        }
    }

    private fun reserve(): Slot = Slot().also { slots.add(it) }

    private fun take(): Slot? {
        if (closed) throw RedisClosedException()
        return idle.removeLastOrNull() ?: if (slots.size < options.maxConnections) reserve() else null
    }

    private suspend fun acquire(): Slot {
        lock.withLock { take() }?.let { return it }
        var acquired: Slot? = null
        var waiting: CompletableDeferred<Unit>? = null
        try {
            return withTimeoutOrNull(options.acquireTimeout) {
                while (acquired == null) {
                    val next = lock.withLock {
                        acquired = take()
                        if (acquired != null) null
                        else {
                            if (waiters.size >= options.maxPendingRequests) throw RedisPoolBusyException()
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
            } ?: throw RedisAcquireTimeoutException()
        } catch (error: Throwable) {
            nonCancellable {
                acquired?.let { release(it, reusable = it.connection != null) }
                lock.withLock {
                    waiting?.let { waiters.remove(it) }
                    signalCapacity()
                }
            }
            throw error
        }
    }

    private suspend fun connect(
        slot: Slot,
        timeout: Duration,
        acquiring: Boolean = false,
    ): RedisConnection {
        return withTimeoutOrNull(timeout) {
            val connection = RedisConnection.open(selector, options)
            try {
                lock.withLock {
                    if (closed) throw RedisClosedException()
                    slot.connection = connection
                }
            } catch (error: Throwable) {
                connection.close()
                throw error
            }
            connection.authenticate()
            connection
        } ?: if (acquiring) throw RedisAcquireTimeoutException() else throw RedisConnectException("Timed out connecting to Redis")
    }

    private suspend fun release(slot: Slot, reusable: Boolean) {
        val retired = lock.withLock {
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

    suspend fun close() = nonCancellable {
        val connections = lock.withLock {
            if (closed) return@nonCancellable
            closed = true
            val open = slots.mapNotNull { it.connection }
            slots.clear()
            idle.clear()
            while (waiters.isNotEmpty()) waiters.removeFirst().complete(Unit)
            open
        }
        warmup.cancel()
        try {
            for (connection in connections) connection.close()
        } finally {
            selector.close()
        }
    }
}
