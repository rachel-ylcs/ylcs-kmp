package love.yinlin.harmony.verification

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.network.tls.TlsPeerUnverifiedException
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.assertFailsWith

internal fun verifyKtorTls() = runBlocking {
    withTimeout(20_000) {
        HttpClient(CIO).use { client ->
            assertFailsWith<TlsPeerUnverifiedException> { client.get("https://localhost:$TLS_PROBE_PORT/tls") }
        }
        HttpClient(CIO) {
            engine { https { trustedCertificatesPem = tlsProbeRoots } }
            install(WebSockets)
        }.use { client ->
            val response = client.get("https://localhost:$TLS_PROBE_PORT/tls")
            check(response.status == HttpStatusCode.OK && response.bodyAsText() == "harmony-tls") { "Unexpected HTTPS response" }
            assertFailsWith<TlsPeerUnverifiedException> { client.get("https://127.0.0.1:$TLS_PROBE_PORT/tls") }
            client.webSocket("wss://localhost:$TLS_PROBE_PORT/wss") {
                val message = "鸿蒙 TLS"
                send(Frame.Text(message))
                check((incoming.receive() as Frame.Text).readText() == message) { "Unexpected WSS response" }
                close()
                check(closeReason.await()?.code == CloseReason.Codes.NORMAL.code) { "WSS did not close normally" }
            }
        }
    }
}
