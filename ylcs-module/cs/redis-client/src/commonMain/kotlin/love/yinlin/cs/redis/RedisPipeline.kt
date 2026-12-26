package love.yinlin.cs.redis

import kotlin.time.Duration

/** Collects commands without I/O. The client submits them after the block completes. */
class RedisPipeline internal constructor(options: RedisClientOptions) {
    private val maxCommands = options.maxPipelineCommands
    internal val writer = RespWriter(options.maxRequestBytes)
    internal var size = 0
        private set
    private var sealed = false

    fun ping() = append(RedisCommand.PING, [])
    fun get(key: String) = get(key.encodeToByteArray())
    fun get(key: ByteArray) = append(RedisCommand.GET, [key])

    fun set(key: String, value: String, ttl: Duration? = null) =
        set(key.encodeToByteArray(), value.encodeToByteArray(), ttl)

    fun set(key: ByteArray, value: ByteArray, ttl: Duration? = null) =
        append(RedisCommand.SET, redisSetArguments(key, value, ttl))

    fun del(key: String, vararg more: String) = append(RedisCommand.DEL, buildList {
        add(key.encodeToByteArray())
        for (item in more) add(item.encodeToByteArray())
    })

    fun del(key: ByteArray, vararg more: ByteArray) = append(RedisCommand.DEL, buildList {
        add(key)
        addAll(more)
    })

    internal fun seal() {
        sealed = true
    }

    private fun append(command: RedisCommand, arguments: List<ByteArray>) {
        check(!sealed) { "Redis pipeline has already been submitted" }
        require(size < maxCommands) { "Redis pipeline exceeds the configured command limit" }
        writer.append(command, arguments)
        size++
    }
}
