package love.yinlin.harmony.verification

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.plugins.sse.serverSentEvents
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.http.parseHeaderValue
import io.ktor.http.websocket.websocketServerAccept
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.writeFully
import io.ktor.websocket.Frame
import io.ktor.websocket.RawWebSocket
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

private const val EVENT_DATA = "鸿蒙事件"
private const val SOCKET_MESSAGE = "鸿蒙双向消息"

internal suspend fun verifyKtorStreaming() = coroutineScope {
    val selector = SelectorManager(Dispatchers.IO)
    try {
        aSocket(selector).tcp().bind("127.0.0.1", 0).use { listener ->
            val port = (listener.localAddress as InetSocketAddress).port
            val peer = async {
                listener.accept().use { it.sendProbeEvent() }
                listener.accept().use { it.echoProbeWebSocket() }
            }
            HttpClient(CIO) {
                install(SSE)
                install(WebSockets)
            }.use { client ->
                client.serverSentEvents("http://localhost:$port/events") {
                    val event = incoming.first()
                    check(event.id == "42" && event.event == "probe" && event.data == EVENT_DATA) { "Unexpected SSE payload" }
                }
                client.webSocket("ws://localhost:$port/socket") {
                    send(Frame.Text(SOCKET_MESSAGE))
                    val message = incoming.receive() as Frame.Text
                    check(message.readText() == SOCKET_MESSAGE) { "Unexpected WebSocket echo" }
                    close()
                }
            }
            peer.await()
        }
    }
    finally {
        selector.close()
    }
}

private suspend fun Socket.sendProbeEvent() {
    val headers = openReadChannel().readKtorProbeRequest("/events")
    val accept = headers.filter { it.startsWith("Accept:", ignoreCase = true) }.flatMap { parseHeaderValue(it.substringAfter(':')) }
    check(accept.any { it.value.equals("text/event-stream", ignoreCase = true) }) { "Unexpected SSE Accept values $accept" }
    val body = "id: 42\nevent: probe\ndata: $EVENT_DATA\n\n".encodeToByteArray()
    val output = openWriteChannel(autoFlush = true)
    output.writeFully("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".encodeToByteArray())
    output.writeFully(body)
    output.flushAndClose()
}

private suspend fun Socket.echoProbeWebSocket() {
    val input = openReadChannel()
    val headers = input.readKtorProbeRequest("/socket")
    val key = headers.single { it.startsWith("Sec-WebSocket-Key:", ignoreCase = true) }.substringAfter(':').trim()
    val output = openWriteChannel(autoFlush = true)
    output.writeFully("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${websocketServerAccept(key)}\r\n\r\n".encodeToByteArray())
    val peer = RawWebSocket(input, output, coroutineContext = coroutineContext)
    try {
        val message = peer.incoming.receive() as Frame.Text
        check(message.readText() == SOCKET_MESSAGE) { "Unexpected WebSocket request" }
        peer.send(Frame.Text(message.readText()))
        peer.send(peer.incoming.receive() as Frame.Close)
        peer.flush()
    }
    finally {
        peer.cancel()
    }
}
