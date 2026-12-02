package love.yinlin.harmony.verification

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readLineStrict
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

@Serializable
private data class LoopbackResponse(val message: String)

internal fun verifyKtorClient() = runBlocking {
    withTimeout(10_000) {
        verifyKtorCompression()
        val responses: List<Pair<String, ByteArray>> = [
            "identity" to """{"message":"鸿蒙原生网络"}""".encodeToByteArray(),
            "gzip" to Base64.decode("H4sIAAAAAAAC/wEgAN//eyJtZXNzYWdlIjoi6bi/6JKZ5Y6f55Sf572R57ucIn1O8AhRIAAAAA=="),
            "deflate" to Base64.decode("eJwBIADf/3sibWVzc2FnZSI6Ium4v+iSmeWOn+eUn+e9kee7nCJ9BeARsg=="),
            "deflate" to Base64.decode("ASAA3/97Im1lc3NhZ2UiOiLpuL/okpnljp/nlJ/nvZHnu5wifQ==")
        ]
        val selector = SelectorManager(Dispatchers.IO)
        try {
            aSocket(selector).tcp().bind("127.0.0.1", 0).use { listener ->
                val port = (listener.localAddress as InetSocketAddress).port
                val server = async {
                    for ((encoding, body) in responses) {
                        listener.accept().use { socket ->
                            val input = socket.openReadChannel()
                            val headers = input.readKtorProbeRequest("/check")
                            check(headers.any { it.equals("Accept: application/json", ignoreCase = true) }) { "Missing JSON Accept header" }
                            val advertised = headers.single { it.startsWith("Accept-Encoding:", ignoreCase = true) }
                                .substringAfter(':').split(',').map(String::trim).toSet()
                            val expected: Set<String> = ["identity", "gzip", "deflate"]
                            check(advertised == expected) { "Unexpected Accept-Encoding values $advertised" }
                            val output = socket.openWriteChannel(autoFlush = true)
                            output.writeFully("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Encoding: $encoding\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".encodeToByteArray())
                            output.writeFully(body)
                            output.flushAndClose()
                        }
                    }
                }
                HttpClient(CIO) {
                    install(ContentNegotiation) { json() }
                    install(ContentEncoding) {
                        identity()
                        gzip()
                        deflate()
                    }
                }.use { client ->
                    for ((encoding, _) in responses) {
                        val response = client.get("http://localhost:$port/check")
                        check(response.status == HttpStatusCode.OK)
                        check(response.headers[HttpHeaders.ContentEncoding] == null) { "$encoding encoding was not decoded" }
                        check(response.body<LoopbackResponse>().message == "鸿蒙原生网络") { "Unexpected $encoding JSON response" }
                    }
                }
                server.await()
            }
        }
        finally {
            selector.close()
        }
        verifyKtorStreaming()
    }
}

internal suspend fun ByteReadChannel.readKtorProbeRequest(path: String): List<String> {
    check(readLineStrict(4096) == "GET $path HTTP/1.1") { "Unexpected Ktor request line for $path" }
    return buildList {
        while (true) {
            val header = checkNotNull(readLineStrict(4096)) { "Incomplete HTTP request headers" }
            if (header.isEmpty()) break
            add(header)
        }
    }
}
