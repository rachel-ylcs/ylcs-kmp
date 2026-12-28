package love.yinlin.cs.service

import love.yinlin.cs.APIScope
import love.yinlin.cs.ServerService
import love.yinlin.cs.redis.RedisClient
import love.yinlin.cs.redis.RedisException
import love.yinlin.exception.catchingError
import love.yinlin.exception.catchingNull
import love.yinlin.lang.then
import love.yinlin.serialization.to

class RedisService private constructor(
    scope: APIScope,
    val client: RedisClient,
) : ServerService(scope) {
    constructor(scope: APIScope) : this(scope, RedisClient())

    override val name: String = "redis"

    override val isActive: Boolean get() = client.isActive

    override suspend fun onStart() {
        val config: RedisConfig = catchingNull { scope.engine.config[name]?.to<RedisConfig>() } ?: RedisConfig()

        catchingError { client.open(config.asClientOptions) }?.then {
            if (it !is RedisException) throw it
            scope.logger.warn("Service | Redis connection failed.")
            return
        }

        if (isActive) scope.logger.info("Service | Redis Started.")
    }

    override suspend fun onClose() {
        if (isActive) client.close()
    }
}
