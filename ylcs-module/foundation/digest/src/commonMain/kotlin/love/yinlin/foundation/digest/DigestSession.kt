package love.yinlin.foundation.digest

import love.yinlin.exception.cleaning
import love.yinlin.io.IncrementalSession

internal abstract class DigestSession<Input, Result> : IncrementalSession<Input, Result> {
    private var closed = false

    protected abstract fun sizeOf(data: Input): Int
    protected abstract fun absorb(data: Input, start: Int, end: Int)
    protected abstract fun result(): Result
    protected abstract fun clear()

    final override fun update(data: Input, start: Int, end: Int) {
        check(!closed) { "Digest session is closed" }
        require(start in 0 .. end && end <= sizeOf(data))

        try {
            absorb(data, start, end)
        }
        catch (e: Throwable) {
            close()
            throw e
        }
    }

    final override fun finish(): Result {
        check(!closed) { "Digest session is closed" }
        return cleaning(::result, ::close)
    }

    final override fun close() {
        if (!closed) {
            closed = true
            clear()
        }
    }
}
