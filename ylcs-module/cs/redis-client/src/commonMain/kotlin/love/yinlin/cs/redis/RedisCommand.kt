package love.yinlin.cs.redis

internal enum class RedisCommand(token: String) {
    AUTH("AUTH"),
    DEL("DEL"),
    GET("GET"),
    PING("PING"),
    SET("SET");

    val bytes: ByteArray = token.encodeToByteArray()
}
