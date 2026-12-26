package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully

internal actual fun openRedisTransport(socket: Socket, selector: SelectorManager): RedisTransport =
    ChannelRedisTransport(socket)

private class ChannelRedisTransport(private val socket: Socket) : RedisTransport {
    private val input = socket.openReadChannel()
    private val output = socket.openWriteChannel(autoFlush = false)

    override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        input.readAvailable(buffer, offset, length)

    override suspend fun write(buffer: ByteArray, size: Int) {
        output.writeFully(buffer, 0, size)
        output.flush()
    }

    override fun close() = socket.close()
}
