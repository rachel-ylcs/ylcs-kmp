package love.yinlin.cs.redis

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Connection, pool and protocol limits for one standalone Redis endpoint. */
class RedisClientOptions(
    val host: String = "localhost",
    val port: Int = 6379,
    val username: String? = null,
    val password: String? = null,
    val maxConnections: Int = 32,
    val maxIdleConnections: Int = maxConnections,
    val minIdleConnections: Int = minOf(1, maxIdleConnections),
    val maxPendingRequests: Int = 1024,
    val acquireTimeout: Duration = 10.seconds,
    val connectTimeout: Duration = 5.seconds,
    val commandTimeout: Duration = 10.seconds,
    val maxPipelineCommands: Int = 1024,
    val maxRequestBytes: Int = 16 * 1024 * 1024,
    val maxResponseBytes: Int = 64 * 1024 * 1024,
) {
    init {
        require(host.isNotBlank())
        require(port in 1 .. 65535)
        require(username == null || (username.isNotEmpty() && password != null))
        require(maxConnections > 0)
        require(maxIdleConnections in 0 .. maxConnections)
        require(minIdleConnections in 0 .. maxIdleConnections)
        require(maxPendingRequests >= 0)
        require(acquireTimeout.isPositive() && acquireTimeout.isFinite())
        require(connectTimeout.isPositive() && connectTimeout.isFinite())
        require(commandTimeout.isPositive() && commandTimeout.isFinite())
        require(maxPipelineCommands > 0)
        require(maxRequestBytes >= 64)
        require(maxResponseBytes >= 64)
    }
}
