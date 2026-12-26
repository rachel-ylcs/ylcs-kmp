package love.yinlin.cs.redis

import io.ktor.network.selector.SelectInterest
import io.ktor.network.selector.Selectable
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.cs.redis.winsock.redis_recv
import love.yinlin.cs.redis.winsock.redis_send
import platform.posix.WSAEINTR
import platform.posix.WSAEINPROGRESS
import platform.posix.WSAEWOULDBLOCK
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal actual fun openRedisTransport(socket: Socket, selector: SelectorManager): RedisTransport =
    WindowsRedisTransport(socket, selector)

/** Uses Ktor socket readiness without a separate channel coroutine for each direction. */
@OptIn(ExperimentalAtomicApi::class, ExperimentalForeignApi::class)
private class WindowsRedisTransport(private val socket: Socket, private val selector: SelectorManager) : RedisTransport {
    private data object Closed

    private val selectable = socket as Selectable
    private val descriptor = selectable.descriptor
    private val exchange = AtomicReference<Any?>(null)

    override fun begin(job: Job) {
        if (exchange.compareAndSet(null, job)) return
        if (exchange.load() === Closed) throw RedisClosedException()
        error("Redis socket already has an active exchange")
    }

    override fun end(job: Job) {
        if (!exchange.compareAndSet(job, null)) socket.close()
    }

    override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = buffer.usePinned { redis_recv(descriptor.convert(), it.addressOf(offset), length) }
            if (count > 0) return count
            if (count == 0) return -1
            when (val error = -count) {
                WSAEINTR -> continue
                WSAEWOULDBLOCK, WSAEINPROGRESS -> selector.select(selectable, SelectInterest.READ)
                else -> throw RedisTransportException(IllegalStateException("Winsock recv failed with error $error"))
            }
        }
    }

    override suspend fun write(buffer: ByteArray, size: Int) {
        var offset = 0
        while (offset < size) {
            currentCoroutineContext().ensureActive()
            val count = buffer.usePinned { redis_send(descriptor.convert(), it.addressOf(offset), size - offset) }
            if (count > 0) offset += count
            else if (count == 0) throw RedisTransportException()
            else {
                when (val error = -count) {
                    WSAEINTR -> continue
                    WSAEWOULDBLOCK, WSAEINPROGRESS -> selector.select(selectable, SelectInterest.WRITE)
                    else -> throw RedisTransportException(IllegalStateException("Winsock send failed with error $error"))
                }
            }
        }
    }

    override fun close() {
        // The exchange keeps ownership of the descriptor until its syscall or selector wait has unwound.
        when (val active = exchange.exchange(Closed)) {
            null -> socket.close()
            is Job -> active.cancel(RedisTransportClosed())
        }
    }
}
