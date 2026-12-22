package love.yinlin.foundation.compression

import love.yinlin.io.IncrementalSession

internal abstract class CompressionEncodeSession(
    protected val output: CompressionSinkOutput,
) : IncrementalSession<ByteArray, Unit> {
    private var closed = false
    private var active = false

    final override fun update(data: ByteArray, start: Int, end: Int) {
        check(!closed && !active) { "Compression session is unavailable" }
        if (start !in 0 .. end || end > data.size) throw CompressionInvalidArgumentException("Invalid source range")
        if (start == end) return
        active = true
        try {
            encode(data, start, end)
            output.emit()
        }
        catch (failure: Throwable) {
            closed = true
            throw failure
        }
        finally {
            active = false
        }
    }

    final override fun finish() {
        check(!closed && !active) { "Compression session is unavailable" }
        closed = true
        complete()
        output.emit()
    }

    final override fun close() {
        check(!active) { "Compression session is active" }
        closed = true
    }

    protected abstract fun encode(data: ByteArray, start: Int, end: Int)
    protected abstract fun complete()
}
