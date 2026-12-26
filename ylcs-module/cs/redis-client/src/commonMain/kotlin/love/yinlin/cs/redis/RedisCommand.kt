package love.yinlin.cs.redis

import kotlin.time.Duration

internal enum class RedisCommand(token: String) {
    AUTH("AUTH"),
    DEL("DEL"),
    GET("GET"),
    PING("PING"),
    SET("SET");

    val bytes: ByteArray = token.encodeToByteArray()
}

private val px = "PX".encodeToByteArray()
private val ex = "EX".encodeToByteArray()

internal fun redisSetArguments(key: ByteArray, value: ByteArray, ttl: Duration?, seconds: Boolean = false): List<ByteArray> {
    if (ttl == null) return [key, value]
    val amount = if (seconds) ttl.inWholeSeconds else ttl.inWholeMilliseconds
    require(ttl.isFinite() && amount > 0) { "Redis expiration must be positive and at least one unit" }
    return [key, value, if (seconds) ex else px, amount.toString().encodeToByteArray()]
}
