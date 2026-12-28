@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
package love.yinlin.cs.redis

import kotlinx.benchmark.*
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(BenchmarkTimeUnit.MICROSECONDS)
open class RedisRespBenchmark {
    @Param("1", "128")
    var commands: Int = 1

    private val arguments: List<ByteArray> = ["sample".encodeToByteArray(), ByteArray(256) { it.toByte() }]
    private val writer = RespWriter(1024 * 1024)
    private lateinit var payload: ByteArray

    @Setup
    open fun prepare() {
        val reply = "$256\r\n".encodeToByteArray() + arguments[1] + "\r\n".encodeToByteArray()
        payload = ByteArray(reply.size * commands)
        repeat(commands) { reply.copyInto(payload, it * reply.size) }
    }

    @Benchmark
    open fun encodeCommands(): Int {
        writer.clear()
        repeat(commands) { writer.append(RedisCommand.SET, arguments) }
        return writer.size
    }

    @Benchmark
    open fun decodeBulkReplies(): Int {
        var result: Result<Int>? = null
        val decode: suspend () -> Int = { readReplies() }
        decode.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
        return checkNotNull(result).getOrThrow()
    }

    private suspend fun readReplies(): Int {
        var position = 0
        val reader = RespReader({ target, offset, length ->
            if (position == payload.size) -1
            else {
                val count = minOf(length, payload.size - position)
                payload.copyInto(target, offset, position, position + count)
                position += count
                count
            }
        }, payload.size)
        var decoded = 0
        repeat(commands) { decoded += (reader.read() as RedisReply.Bytes).value.size }
        return decoded
    }
}
