package love.yinlin.cs.redis

import kotlin.time.Duration

/** Coroutine-based, pooled RESP2 client for a single Redis endpoint. */
class RedisClient private constructor(
    private val options: RedisClientOptions,
    private val pool: RedisConnectionPool,
) {
    suspend fun ping() {
        request(RedisCommand.PING, []).expectText("PONG")
    }

    suspend fun get(key: String): String? = getBytes(key.encodeToByteArray())?.decodeToString()

    suspend fun getBytes(key: ByteArray): ByteArray? = when (val reply = request(RedisCommand.GET, [key])) {
        is RedisReply.Bytes -> reply.value
        RedisReply.NullBulk -> null
        else -> throw RedisProtocolException("Unexpected Redis GET reply")
    }

    suspend fun set(key: String, value: String, ttl: Duration? = null) =
        set(key.encodeToByteArray(), value.encodeToByteArray(), ttl)

    suspend fun set(key: ByteArray, value: ByteArray, ttl: Duration? = null) {
        request(RedisCommand.SET, redisSetArguments(key, value, ttl)).expectText("OK")
    }

    /** Stores a value with a TTL measured in whole seconds. */
    suspend fun setEx(key: String, value: String, ttl: Duration) {
        val arguments = redisSetArguments(key.encodeToByteArray(), value.encodeToByteArray(), ttl, seconds = true)
        request(RedisCommand.SET, arguments).expectText("OK")
    }

    suspend fun del(key: String, vararg more: String): Long = delete(buildList {
        add(key.encodeToByteArray())
        for (item in more) add(item.encodeToByteArray())
    })

    suspend fun del(key: ByteArray, vararg more: ByteArray): Long = delete(buildList {
        add(key)
        addAll(more)
    })

    /**
     * Sends the collected commands together and reads every reply in command order.
     * Redis command errors appear in the list as [RedisReply.Error].
     */
    suspend fun pipeline(block: RedisPipeline.() -> Unit): List<RedisReply> {
        val pipeline = RedisPipeline(options)
        try {
            pipeline.block()
        } finally {
            pipeline.seal()
        }
        if (pipeline.size == 0) return []
        return pool.use { it.pipeline(pipeline) }
    }

    suspend fun close() = pool.close()

    private suspend fun delete(keys: List<ByteArray>): Long = when (val reply = request(RedisCommand.DEL, keys)) {
        is RedisReply.Integer -> reply.value
        else -> throw RedisProtocolException("Unexpected Redis DEL reply")
    }

    private suspend fun request(command: RedisCommand, args: List<ByteArray>): RedisReply {
        val reply = pool.use { it.request(command, args) }
        if (reply is RedisReply.Error) throw RedisCommandException(reply.message)
        return reply
    }

    private fun RedisReply.expectText(value: String) {
        if (this !is RedisReply.Text || this.value != value) throw RedisProtocolException("Unexpected Redis status reply")
    }

    companion object {
        /** Opens the initial pool connection and starts warming the remaining idle connections. */
        suspend fun connect(options: RedisClientOptions = RedisClientOptions()): RedisClient {
            val pool = RedisConnectionPool(options)
            try {
                pool.initialize()
                return RedisClient(options, pool)
            } catch (error: Throwable) {
                pool.close()
                throw error
            }
        }
    }
}
