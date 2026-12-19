package love.yinlin.cs

import io.ktor.server.websocket.WebSocketServerSession
import io.ktor.websocket.Frame
import io.ktor.websocket.send
import kotlinx.coroutines.cancel

abstract class SocketsManager(val session: Any) {
    abstract suspend fun onMessage(msg: String)
    abstract suspend fun onError(err: Throwable)
    abstract suspend fun onClose()

    protected suspend fun send(data: String) = (session as WebSocketServerSession).send(data)

    protected fun sendOrCancel(data: String) {
        val connection = session as WebSocketServerSession
        if (connection.outgoing.trySend(Frame.Text(data)).isFailure) connection.cancel()
    }
}
