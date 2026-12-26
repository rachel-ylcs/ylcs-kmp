package love.yinlin.cs.redis

sealed class RedisException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class RedisClosedException internal constructor() : RedisException("Redis client is closed")
class RedisPoolBusyException internal constructor() : RedisException("Redis connection wait queue is full")
class RedisAcquireTimeoutException internal constructor() : RedisException("Timed out acquiring a Redis connection")
class RedisConnectException internal constructor(message: String, cause: Throwable? = null) : RedisException(message, cause)
class RedisAuthenticationException internal constructor() : RedisException("Redis authentication failed")
class RedisCommandException internal constructor(message: String) : RedisException(message)
class RedisUnsupportedPlatformException internal constructor(cause: Throwable) :
    UnsupportedOperationException("Redis TCP requires Node.js when running the JS or Wasm JS target", cause)

/** A command might already have been executed when the reply becomes unavailable. */
sealed class RedisExchangeException(message: String, cause: Throwable? = null) : RedisException(message, cause)

class RedisCommandTimeoutException internal constructor() : RedisExchangeException("Timed out exchanging a Redis request")
class RedisTransportException internal constructor(cause: Throwable? = null) : RedisExchangeException("Redis connection was interrupted", cause)
class RedisProtocolException internal constructor(message: String) : RedisExchangeException(message)
