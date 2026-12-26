package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job

internal interface RedisTransport {
    fun begin(job: Job) {}
    fun end(job: Job) {}
    suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int
    suspend fun write(buffer: ByteArray, size: Int)
    fun close()
}

internal class RedisTransportClosed : CancellationException("Redis connection was closed")

internal expect fun openRedisTransport(socket: Socket, selector: SelectorManager): RedisTransport
