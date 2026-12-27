package love.yinlin.cs.redis

import love.yinlin.concurrent.Mutex
import love.yinlin.coroutines.Coroutines

class RedisPipeline internal constructor(options: RedisClientOptions) : RedisExecutor() {
    private val lock = Mutex()
    private val maxCommands = options.maxPipelineCommands
    internal val writer = RespWriter(options.maxRequestBytes)
    internal var size = 0
        private set
    private var sealed = false

    override suspend fun execute(command: RedisCommand, arguments: List<ByteArray>): RedisReply? {
        lock.with {
            check(!sealed) { "Redis pipeline has already been submitted" }
            require(size < maxCommands) { "Redis pipeline exceeds the configured command limit" }
            writer.append(command, arguments)
            size++
        }
        return null
    }

    internal suspend fun seal() {
        if (lock.tryLock()) {
            sealed = true
            lock.unlock()
        }
        else {
            Coroutines.wait {
                lock.with { sealed = true }
            }
        }
    }
}
