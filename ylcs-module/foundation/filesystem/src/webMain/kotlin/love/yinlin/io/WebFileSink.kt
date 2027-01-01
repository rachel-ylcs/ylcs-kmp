package love.yinlin.io

import kotlinx.coroutines.await
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.readByteArray
import love.yinlin.exception.catchingError
import love.yinlin.web.observeRejection
import org.khronos.webgl.toInt8Array
import org.w3c.filesystem.FileSystemWritableFileStream
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
class WebFileSink(private val stream: FileSystemWritableFileStream) : RawSink {
    private var lastWrite: Promise<JsAny?>? = null
    private var closing: Promise<JsAny?>? = null
    private var closed = false
    private var deferred = false

    override fun write(source: Buffer, byteCount: Long) {
        require(byteCount in 0L .. source.size)

        check(!closed) { "Sink is closed" }

        var remaining = byteCount

        while (remaining > 0) {
            val count = minOf(remaining, 64L * 1024)
            lastWrite = stream.write(source.readByteArray(count.toInt()).toInt8Array()).observeRejection()
            remaining -= count
        }
    }

    override fun flush() { }

    override fun close() {
        closed = true
        if (!deferred) commit()
    }

    internal fun deferCommit() {
        deferred = true
    }

    internal fun commit() {
        if (closing == null) closing = stream.close().observeRejection()
    }

    internal fun abort() {
        if (closing != null) return

        closed = true
        lastWrite = null
        closing = stream.abort().observeRejection()
    }

    // 在 [close] 之后等待 OPFS 提交并传播写入失败
    suspend fun awaitClosed() {
        val completion = checkNotNull(closing) { "Close the sink before awaiting its completion" }
        val failure = catchingError {
            val _ = completion.await()
        } ?: return
        val _ = lastWrite?.await()
        throw failure
    }
}
