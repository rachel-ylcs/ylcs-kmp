package love.yinlin.cs.redis

import love.yinlin.concurrent.Mutex
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean

class RedisClient : RedisExecutor() {
    private class Session(val options: RedisClientOptions, val pool: RedisConnectionPool)

    private val lifecycle = Mutex()
    private val session = atomic<Session?>(null)
    private val active: Session get() = session.value ?: throw RedisException.Closed()

    val isActive: Boolean get() = session.value != null

    override suspend fun execute(command: RedisCommand, arguments: List<ByteArray>): RedisReply {
        val reply = active.pool.use { it.request(command, arguments) }
        if (reply is RedisReply.Error) throw RedisException.Command(reply.message)
        return reply
    }

    suspend fun pipeline(block: suspend RedisPipeline.() -> Unit): List<RedisReply> {
        val current = active
        val pipeline = RedisPipeline(current.options)
        cleaning({ pipeline.block() }) { pipeline.seal() }
        if (pipeline.size == 0) return []
        return current.pool.use { it.pipeline(pipeline) }
    }

    suspend fun open(options: RedisClientOptions = RedisClientOptions()) = lifecycle.with {
        check(session.value == null) { "Redis client is already open" }
        val pool = RedisConnectionPool(options)
        throwClean({
            pool.initialize()
            session.value = Session(options, pool)
        }) {
            pool.close()
        }
    }

    suspend fun close() {
        Coroutines.wait {
            lifecycle.with {
                session.exchange(null)?.pool?.close()
            }
        }
    }
}
