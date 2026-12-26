package love.yinlin.cs.redis

import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class RespCodecTest {
    @Test
    fun encodesBinaryArgumentsAndRejectsOversizedAppendWithoutChangingTheBatch() {
        val writer = RespWriter(64)
        val value = byteArrayOf(0, 13, 10, -1)
        writer.append(RedisCommand.SET, ["茶".encodeToByteArray(), value])
        val expected = "*3\r\n\$3\r\nSET\r\n\$3\r\n茶\r\n\$4\r\n".encodeToByteArray() + value + "\r\n".encodeToByteArray()
        assertFailsWith<IllegalArgumentException> { writer.append(RedisCommand.SET, [ByteArray(64)]) }
        assertContentEquals(expected, writer.bytes.copyOf(writer.size))
    }

    @Test
    fun readsFragmentedAndConsecutiveReplies() = runTest {
        val channel = ByteChannel()
        val reader = RespReader(channel, 1024)
        val payload = "*4\r\n\$4\r\n".encodeToByteArray() + byteArrayOf(0, 13, 10, -1) +
            "\r\n\$-1\r\n-ERR test\r\n:-9223372036854775808\r\n+PONG\r\n".encodeToByteArray()
        launch {
            for (byte in payload) {
                channel.writeFully(byteArrayOf(byte))
                channel.flush()
            }
        }
        val replies = assertIs<RedisReply.Array>(reader.read()).values
        assertContentEquals(byteArrayOf(0, 13, 10, -1), assertIs<RedisReply.Bytes>(replies[0]).value)
        assertEquals(RedisReply.NullBulk, replies[1])
        assertEquals(RedisReply.Error("ERR test"), replies[2])
        assertEquals(RedisReply.Integer(Long.MIN_VALUE), replies[3])
        assertEquals(RedisReply.Text("PONG"), reader.read())
    }

    @Test
    fun rejectsMalformedOversizedAndTruncatedReplies() = runTest {
        for (payload in [":9223372036854775808\r\n", "\$1000\r\n", "\$1\r\nx\n\n", "*-2\r\n"]) {
            assertFailsWith<RedisProtocolException> {
                RespReader(ByteReadChannel(payload.encodeToByteArray()), 64).read()
            }
        }
        assertFailsWith<RedisTransportException> {
            RespReader(ByteReadChannel("\$5\r\nxy".encodeToByteArray()), 64).read()
        }
    }
}
