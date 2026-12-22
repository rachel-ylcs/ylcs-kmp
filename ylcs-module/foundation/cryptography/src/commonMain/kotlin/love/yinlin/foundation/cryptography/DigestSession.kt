package love.yinlin.foundation.cryptography

import love.yinlin.io.IncrementalSession

internal abstract class DigestSession<Input, Result> : IncrementalSession<Input, Result> {
    private var closed = false

    final override fun update(data: Input, start: Int, end: Int) {
        check(!closed) { "Digest session is closed" }
        require(start in 0 .. end && end <= sizeOf(data))
        try {
            absorb(data, start, end)
        }
        catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    final override fun finish(): Result {
        check(!closed) { "Digest session is closed" }
        try {
            return result()
        }
        finally {
            close()
        }
    }

    final override fun close() {
        if (!closed) {
            closed = true
            clear()
        }
    }

    protected abstract fun sizeOf(data: Input): Int
    protected abstract fun absorb(data: Input, start: Int, end: Int)
    protected abstract fun result(): Result
    protected abstract fun clear()
}

internal fun <Input, Result> IncrementalDigest<Input, Result>.digestOnce(data: Input, size: Int): Result =
    newDigest().use {
        it.update(data, 0, size)
        it.finish()
    }
