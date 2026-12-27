package love.yinlin.cs.service

import kotlinx.serialization.Serializable
import love.yinlin.cs.redis.RedisClientOptions
import kotlin.time.Duration.Companion.milliseconds

@Serializable
data class RedisConfig(
    val host: String = "localhost",
    val port: Int = 6379,
    val username: String? = null,
    val password: String? = null,
    val maxConnection: Int = 5000,
    val timeoutMillis: Int = 10000,
    val commandTimeoutMillis: Int = 10000,
    val maxPending: Int = 1000,
    val maxIdle: Int = 100,
    val minIdle: Int = 10,
) {
    val asClientOptions: RedisClientOptions get() = RedisClientOptions(
        host = host,
        port = port,
        username = username,
        password = if (username == null && password == null) null else password,
        maxConnections = maxConnection,
        maxIdleConnections = maxIdle,
        minIdleConnections = minIdle,
        maxPendingRequests = maxPending,
        acquireTimeout = timeoutMillis.milliseconds,
        commandTimeout = commandTimeoutMillis.milliseconds,
    )

    override fun toString(): String = "RedisConfig"
}
