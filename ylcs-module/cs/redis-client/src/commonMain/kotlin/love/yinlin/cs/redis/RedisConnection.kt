package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean

internal class RedisConnection(private val socket: Socket, private val options: RedisClientOptions) {
    private val readChannel = socket.openReadChannel()
    private val writeChannel = socket.openWriteChannel(autoFlush = false)
    private val closed = atomic(false)
    private val input = RespReader(readChannel, options.maxResponseBytes)
    private val writer = RespWriter(options.maxRequestBytes)

    suspend fun authenticate() {
        val password = options.password
        if (password != null) {
            val username = options.username
            val bytes = password.encodeToByteArray()

            cleaning({
                val arguments = buildList {
                    if (username != null) add(username.encodeToByteArray())
                    add(bytes)
                }
                val reply = request(RedisCommand.AUTH, arguments)
                if (reply !is RedisReply.Text || reply.value != "OK") throw RedisException.Authentication()
            }) {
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
        List(pipeline.size) {
            currentCoroutineContext().ensureActive()
            input.read()
        }
    }

    private suspend fun <T : Any> exchange(request: RespWriter, read: suspend () -> T): T = try {
        Coroutines.timeoutOrNull(options.commandTimeout) {
            if (closed.value) throw RedisException.Closed()
            input.beginExchange()
            writeChannel.writeFully(request.bytes, 0, request.size)
            writeChannel.flush()
            read()
        } ?: throw RedisException.Exchange.CommandTimeout()
    } catch (error: Exception) {
        currentCoroutineContext().ensureActive()
        if (closed.value) throw RedisException.Closed()
        if (error is CancellationException || error is RedisException) throw error
        throw RedisException.Exchange.Transport(error)
    }

    fun close() {
        if (!closed.compareAndSet(expect = false, update = true)) return
        val cause = RedisException.Closed()
        cleaning({
            readChannel.cancel(cause)
            writeChannel.cancel(cause)
        }, socket::close)
    }

    companion {
        suspend fun open(selector: SelectorManager, options: RedisClientOptions): RedisConnection {
            val socket = try {
                aSocket(selector).tcp().connect(options.host, options.port) {
                    noDelay = true
                    keepAlive = true
                }
            }
            catch (error: UnsupportedOperationException) {
                throw error
            }
            catch (error: CancellationException) {
                throw error
            }
            catch (error: Exception) {
                throw RedisException.Connect("Could not connect to Redis", error)
            }

            return throwClean({ RedisConnection(socket, options) }, socket::close)
        }
    }
}
