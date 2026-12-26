package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull

internal class RedisConnection(private val transport: RedisTransport, private val options: RedisClientOptions) {
    private val input = RespReader(transport::read, options.maxResponseBytes)
    private val writer = RespWriter(options.maxRequestBytes)

    suspend fun authenticate() {
        val password = options.password
        if (password != null) {
            val username = options.username
            val bytes = password.encodeToByteArray()
            try {
                val arguments = if (username == null) listOf(bytes) else listOf(username.encodeToByteArray(), bytes)
                val reply = request(RedisCommand.AUTH, arguments)
                if (reply !is RedisReply.Text || reply.value != "OK") throw RedisAuthenticationException()
            } finally {
                bytes.fill(0)
                writer.bytes.fill(0)
                writer.clear()
            }
        }
    }

    suspend fun request(command: RedisCommand, arguments: List<ByteArray>): RedisReply {
        writer.clear()
        writer.append(command, arguments)
        return exchange(writer) { input.read() }
    }

    suspend fun pipeline(pipeline: RedisPipeline): List<RedisReply> = exchange(pipeline.writer) {
        val replies = ArrayList<RedisReply>(pipeline.size)
        repeat(pipeline.size) {
            currentCoroutineContext().ensureActive()
            replies.add(input.read())
        }
        replies
    }

    private suspend fun <T : Any> exchange(request: RespWriter, read: suspend () -> T): T {
        try {
            return withTimeoutOrNull(options.commandTimeout) {
                val job = coroutineContext.job
                transport.begin(job)
                try {
                    input.beginExchange()
                    transport.write(request.bytes, request.size)
                    read()
                } finally {
                    transport.end(job)
                }
            } ?: throw RedisCommandTimeoutException()
        } catch (_: RedisTransportClosed) {
            currentCoroutineContext().ensureActive()
            throw RedisClosedException()
        } catch (error: CancellationException) {
            throw error
        } catch (error: RedisException) {
            throw error
        } catch (error: Exception) {
            throw RedisTransportException(error)
        }
    }

    fun close() {
        transport.close()
    }

    companion object {
        suspend fun open(selector: SelectorManager, options: RedisClientOptions): RedisConnection {
            val socket = try {
                aSocket(selector).tcp().connect(options.host, options.port) {
                    noDelay = true
                    keepAlive = true
                }
            } catch (error: UnsupportedOperationException) {
                throw RedisUnsupportedPlatformException(error)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                throw RedisConnectException("Could not connect to Redis", error)
            }
            try {
                return RedisConnection(openRedisTransport(socket, selector), options)
            } catch (error: Throwable) {
                socket.close()
                throw error
            }
        }
    }
}
