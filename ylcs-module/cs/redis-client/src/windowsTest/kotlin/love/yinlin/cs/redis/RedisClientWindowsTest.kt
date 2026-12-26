package love.yinlin.cs.redis

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import platform.posix.getenv
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class RedisClientWindowsTest {
    @OptIn(ExperimentalForeignApi::class)
    @Test
    fun redisIntegration() = runBlocking {
        val port = getenv("RACHEL_REDIS_TEST_PORT")?.toKString()?.toInt() ?: return@runBlocking
        val host = getenv("RACHEL_REDIS_TEST_HOST")?.toKString() ?: "127.0.0.1"
        val password = getenv("RACHEL_REDIS_TEST_PASSWORD")?.toKString()
        if (password != null) {
            assertFailsWith<RedisAuthenticationException> {
                RedisClient.connect(RedisClientOptions(host, port, password = "wrong-$password"))
            }
        }
        val client = RedisClient.connect(RedisClientOptions(host, port, password = password, maxConnections = 4, minIdleConnections = 2))
        val prefix = "rachel-redis-test:${Random.nextLong()}:"
        val text = "${prefix}text"
        val binary = "${prefix}binary".encodeToByteArray()
        try {
            client.ping()
            assertNull(client.get(text))
            client.set(text, "")
            assertEquals("", client.get(text))
            val bytes = ByteArray(30_000) { it.toByte() }
            client.set(binary, bytes)
            assertContentEquals(bytes, client.getBytes(binary))
            val replies = client.pipeline {
                set(text, "银临茶舍")
                get(text)
                del(text)
                get(text)
            }
            assertEquals(RedisReply.Text("OK"), replies[0])
            assertEquals("银临茶舍", assertIs<RedisReply.Bytes>(replies[1]).value.decodeToString())
            assertEquals(RedisReply.Integer(1), replies[2])
            assertEquals(RedisReply.NullBulk, replies[3])

            val _ = (0 .. 31).map { index ->
                async(Dispatchers.Default) {
                    val key = "$prefix$index"
                    client.setEx(key, key, 10.seconds)
                    assertEquals(key, client.get(key))
                    assertEquals(1L, client.del(key))
                }
            }.awaitAll()

            client.set(text, "expires", 100.milliseconds)
            withTimeout(3.seconds) {
                while (client.get(text) != null) delay(25.milliseconds)
            }
            assertEquals(1L, client.del(binary))
        } finally {
            try {
                client.del(text, binary.decodeToString())
            } finally {
                client.close()
            }
        }
    }

    @Test
    fun cancellationDiscardsTheStreamAndWakesThePoolWaiter() = runBlocking<Unit> {
        val selector = SelectorManager(Dispatchers.Default)
        val server = aSocket(selector).tcp().bind("127.0.0.1", 0)
        val port = assertIs<InetSocketAddress>(server.localAddress).port
        val firstRequest = CompletableDeferred<Unit>()
        val lastReplyReceived = CompletableDeferred<Unit>()
        val peer = launch {
            val first = server.accept()
            try {
                val reader = RespReader(first.openReadChannel(), 1024)
                assertIs<RedisReply.Array>(reader.read())
                firstRequest.complete(Unit)
                assertFailsWith<RedisTransportException> { reader.read() }
            } finally {
                first.close()
            }
            val second = server.accept()
            try {
                val reader = RespReader(second.openReadChannel(), 1024)
                assertIs<RedisReply.Array>(reader.read())
                assertIs<RedisReply.Array>(reader.read())
                val output = second.openWriteChannel(autoFlush = true)
                output.writeFully("-ERR test\r\n+PONG\r\n".encodeToByteArray())
                assertIs<RedisReply.Array>(reader.read())
                output.writeFully("+PONG\r\n".encodeToByteArray())
                lastReplyReceived.await()
            } finally {
                second.close()
            }
        }
        try {
            withTimeout(10.seconds) {
                val client = RedisClient.connect(RedisClientOptions(port = port, host = "127.0.0.1", maxConnections = 1, maxPendingRequests = 1))
                try {
                    val slow = launch { client.ping() }
                    firstRequest.await()
                    val next = async(start = CoroutineStart.UNDISPATCHED) {
                        client.pipeline {
                            ping()
                            ping()
                        }
                    }
                    assertFailsWith<RedisPoolBusyException> { client.ping() }
                    slow.cancelAndJoin()
                    assertEquals([RedisReply.Error("ERR test"), RedisReply.Text("PONG")], next.await())
                    client.ping()
                    lastReplyReceived.complete(Unit)
                } finally {
                    client.close()
                }
                assertFailsWith<RedisClosedException> { client.ping() }
                peer.join()
            }
        } finally {
            server.close()
            peer.cancelAndJoin()
            selector.close()
        }
    }

    @Test
    fun closeWakesAnActiveSocketReadAndAPendingRequest() = runBlocking {
        val selector = SelectorManager(Dispatchers.Default)
        val server = aSocket(selector).tcp().bind("127.0.0.1", 0)
        val port = assertIs<InetSocketAddress>(server.localAddress).port
        val requestReceived = CompletableDeferred<Unit>()
        val peer = launch {
            val socket = server.accept()
            try {
                val reader = RespReader(socket.openReadChannel(), 1024)
                assertIs<RedisReply.Array>(reader.read())
                requestReceived.complete(Unit)
                assertFailsWith<RedisTransportException> { reader.read() }
            } finally {
                socket.close()
            }
        }
        try {
            withTimeout(10.seconds) {
                val client = RedisClient.connect(RedisClientOptions(host = "127.0.0.1", port = port, maxConnections = 1))
                try {
                    val active = launch { assertFailsWith<RedisClosedException> { client.ping() } }
                    requestReceived.await()
                    val pending = launch(start = CoroutineStart.UNDISPATCHED) {
                        assertFailsWith<RedisClosedException> { client.ping() }
                    }
                    client.close()
                    active.join()
                    pending.join()
                    peer.join()
                } finally {
                    client.close()
                }
            }
        } finally {
            server.close()
            peer.cancelAndJoin()
            selector.close()
        }
    }
}
