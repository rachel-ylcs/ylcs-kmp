package love.yinlin.foundation.cryptography

import kotlinx.io.Sink
import love.yinlin.io.IncrementalSession

internal abstract class CipherSession(protected val output: Sink) : IncrementalSession<ByteArray, Unit> {
    private var active = false
    private var closed = false

    final override fun update(data: ByteArray, start: Int, end: Int) {
        check(!closed && !active) { "Cipher session is unavailable" }
        require(start in 0 .. end && end <= data.size)
        if (start == end) return
        active = true
        try {
            transform(data, start, end)
        }
        catch (failure: Throwable) {
            closed = true
            clear()
            throw failure
        }
        finally {
            active = false
        }
    }

    final override fun finish() {
        check(!closed && !active) { "Cipher session is unavailable" }
        closed = true
        try {
            complete()
        }
        finally {
            clear()
        }
    }

    final override fun close() {
        check(!active) { "Cipher session is active" }
        if (!closed) {
            closed = true
            clear()
        }
    }

    protected abstract fun transform(data: ByteArray, start: Int, end: Int)
    protected abstract fun clear()
    protected open fun complete() {}
}
