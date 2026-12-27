package love.yinlin.cs.redis

sealed class RedisException(message: String, cause: Throwable? = null) : RuntimeException(message, cause) {
    class Closed internal constructor() : RedisException("Redis client is closed")
    class PoolBusy internal constructor() : RedisException("Redis connection wait queue is full")
    class AcquireTimeout internal constructor() : RedisException("Timed out acquiring a Redis connection")
    class Connect internal constructor(message: String, cause: Throwable? = null) : RedisException(message, cause)
    class Authentication internal constructor() : RedisException("Redis authentication failed")
    class Command internal constructor(message: String) : RedisException(message)
    sealed class Exchange(message: String, cause: Throwable? = null) : RedisException(message, cause) {
        class CommandTimeout internal constructor() : Exchange("Timed out exchanging a Redis request")
        class Transport internal constructor(cause: Throwable? = null) : Exchange("Redis connection was interrupted", cause)
        class Protocol internal constructor(message: String) : Exchange(message)
    }
}
