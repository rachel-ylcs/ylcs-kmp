package love.yinlin.cs.redis

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds

class RedisRespTest {
    private fun reader(bytes: ByteArray, chunk: Int = bytes.size, limit: Int = bytes.size): RespReader {
        var position = 0
        return RespReader({ target, offset, size ->
            if (position == bytes.size) -1
            else {
                val count = minOf(size, chunk, bytes.size - position)
                bytes.copyInto(target, offset, position, position + count)
                position += count
                count
            }
        }, limit)
    }

    @Test
    fun encodesBinaryArgumentsAndEmptyStrings() {
        val writer = RespWriter(128)
        val binary: ByteArray = [0, 13, 10, -1]
        writer.append(RedisCommand.SET, ["k".encodeToByteArray(), binary])
        writer.append(RedisCommand.GET, [ByteArray(0)])
        val expected = "*3\r\n$3\r\nSET\r\n$1\r\nk\r\n$4\r\n".encodeToByteArray() + binary + "\r\n*2\r\n$3\r\nGET\r\n$0\r\n\r\n".encodeToByteArray()
        assertContentEquals(expected, writer.bytes.copyOf(writer.size))
    }

    @Test
    fun readsFragmentedAndNestedRepliesAndKeepsFollowingFrames() = runTest {
        val valid = "*4\r\n+OK\r\n:-9223372036854775808\r\n$-1\r\n*1\r\n$3\r\na\r\n\r\n:9223372036854775807\r\n".encodeToByteArray()
        val reader = reader(valid, chunk = 1)
        val result = assertIs<RedisReply.Array>(reader.read()).values
        assertEquals(RedisReply.Text("OK"), result[0])
        assertEquals(RedisReply.Integer(Long.MIN_VALUE), result[1])
        assertEquals(RedisReply.NullBulk, result[2])
        val nested = assertIs<RedisReply.Array>(result[3])
        assertContentEquals("a\r\n".encodeToByteArray(), assertIs<RedisReply.Bytes>(nested.values.single()).value)
        assertEquals(RedisReply.Integer(Long.MAX_VALUE), reader.read())
    }

    @Test
    fun rejectsOverflowInvalidTerminatorsOversizedAndTruncatedFrames() = runTest {
        for (wire in [":9223372036854775808\r\n", ":-9223372036854775809\r\n", "+OK\rX", "$-2\r\n", "*99999\r\n"]) {
            assertFailsWith<RedisException.Exchange.Protocol> { reader(wire.encodeToByteArray()).read() }
        }
        assertFailsWith<RedisException.Exchange.Protocol> {
            reader("$4\r\ndata\r\n".encodeToByteArray(), limit = 9).read()
        }
        assertFailsWith<RedisException.Exchange.Transport> {
            reader("$4\r\nda".encodeToByteArray(), limit = 16).read()
        }
    }

    @Test
    fun readsLargePayloadAndResetsBudgetWithoutDiscardingBufferedBytes() = runTest {
        val payload = ByteArray(24_000) { it.toByte() }
        val reader = reader("$24000\r\n".encodeToByteArray() + payload + "\r\n".encodeToByteArray())
        assertContentEquals(payload, assertIs<RedisReply.Bytes>(reader.read()).value)

        val buffered = reader("+OK\r\n:1\r\n".encodeToByteArray(), limit = 5)
        assertEquals(RedisReply.Text("OK"), buffered.read())
        buffered.beginExchange()
        assertEquals(RedisReply.Integer(1L), buffered.read())
    }

    @Test
    fun pipelineEnforcesLimitsWithoutLeavingPartialCommands() = runTest {
        val pipeline = RedisPipeline(RedisClientOptions(maxPipelineCommands = 2, maxRequestBytes = 64))
        pipeline.ping()
        val beforeFailure = pipeline.writer.size
        assertFailsWith<IllegalArgumentException> { pipeline.set("key", "a".repeat(80), null) }
        assertEquals(beforeFailure, pipeline.writer.size)
        assertEquals(1, pipeline.size)

        pipeline.set("key", "value", 15.milliseconds)
        assertEquals(2, pipeline.size)
        assertEquals(
            "*1\r\n$4\r\nPING\r\n*5\r\n$3\r\nSET\r\n$3\r\nkey\r\n$5\r\nvalue\r\n$2\r\nPX\r\n$2\r\n15\r\n",
            pipeline.writer.bytes.decodeToString(endIndex = pipeline.writer.size)
        )
        assertFailsWith<IllegalArgumentException> { pipeline.ping() }
        pipeline.seal()
        assertFailsWith<IllegalStateException> { pipeline.ping() }
    }
}
