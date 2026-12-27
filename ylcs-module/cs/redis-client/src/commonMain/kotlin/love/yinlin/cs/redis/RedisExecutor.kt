package love.yinlin.cs.redis

import kotlin.time.Duration
import kotlin.jvm.JvmName

abstract class RedisExecutor {
    companion {
        private val PX: ByteArray = [0x50.toByte(), 0x58.toByte()]
    }

    internal abstract suspend fun execute(command: RedisCommand, arguments: List<ByteArray>): RedisReply?

    private fun checkReplyText(reply: RedisReply?, text: String) {
        if (reply != null) {
            if ((reply !is RedisReply.Text) || (reply.value != text)) {
                throw RedisException.Exchange.Protocol("Unexpected Redis reply, expected $text")
            }
        }
    }

    suspend fun ping() {
        checkReplyText(execute(RedisCommand.PING, []), "PONG")
    }

    suspend operator fun get(key: ByteArray): ByteArray? = when (val result = execute(RedisCommand.GET, [key])) {
        null, is RedisReply.NullBulk -> null
        is RedisReply.Bytes -> result.value
        else -> throw RedisException.Exchange.Protocol("Unexpected Redis GET reply")
    }

    suspend operator fun get(key: String): String? = get(key.encodeToByteArray())?.decodeToString()

    suspend fun set(key: ByteArray, value: ByteArray, ttl: Duration? = null) {
        val args = buildList {
            add(key)
            add(value)
            if (ttl != null) {
                val amount = ttl.inWholeMilliseconds
                require(ttl.isFinite() && amount > 0) { "Redis expiration must be at least one millisecond" }
                add(PX)
                add(amount.toString().encodeToByteArray())
            }
        }
        checkReplyText(execute(RedisCommand.SET, args), "OK")
    }

    suspend fun set(key: String, value: String, ttl: Duration?) = set(key.encodeToByteArray(), value.encodeToByteArray(), ttl)

    suspend operator fun set(key: String, value: String) = set(key, value, null)

    @JvmName("delByteArrayList")
    suspend fun del(keys: List<ByteArray>): Long = if (keys.isEmpty()) 0L else when (val reply = execute(RedisCommand.DEL, keys)) {
        null -> 0L
        is RedisReply.Integer -> reply.value
        else -> throw RedisException.Exchange.Protocol("Unexpected Redis DEL reply")
    }

    @JvmName("delStringList")
    suspend fun del(keys: List<String>): Long = del(keys.map { it.encodeToByteArray() })

    suspend fun del(key: ByteArray): Long = del([key])

    suspend fun del(key: String): Long = del([key])
}
