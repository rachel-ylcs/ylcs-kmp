package love.yinlin.foundation.compression

import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.SyncFuture
import love.yinlin.coroutines.emptyContext
import love.yinlin.io.IncrementalSession
import kotlin.coroutines.Continuation
import kotlin.coroutines.startCoroutine

internal class CompressionDecodeSession(
    private val output: CompressionSinkOutput,
    decode: suspend (CompressionStreamInput, CompressionDecodeOutput) -> Unit,
) : CompressionStreamInput(), IncrementalSession<ByteArray, Unit> {
    private class BytesInput(private val data: ByteArray) : CompressionStreamInput() {
        private val source = CompressionInput(data)
        override val position: Int get() = source.position

        override suspend fun readOrEnd(): Int = if (source.remaining == 0) -1 else source.readByte()
        override suspend fun consume(block: (ByteArray, Int, Int) -> Int): Boolean {
            if (source.remaining == 0) return false
            source.skip(block(data, source.position, source.end))
            return true
        }

        override suspend fun copyTo(output: CompressionDecodeOutput, count: Int) {
            source.requireBytes(count)
            output.write(data, source.position, count)
            source.skip(count)
        }
    }

    companion {
        internal fun decodeOnce(
            data: ByteArray,
            output: CompressionOutput,
            decode: suspend (CompressionStreamInput, CompressionDecodeOutput) -> Unit,
        ) {
            val input = BytesInput(data)

            val parse: suspend () -> Unit = { decode(input, output) }
            var completed: Result<Unit>? = null
            parse.startCoroutine(object : Continuation<Unit> {
                override val context = emptyContext
                override fun resumeWith(result: Result<Unit>) {
                    completed = result
                }
            })

            checkNotNull(completed).getOrThrow()
        }
    }

    private var bytes: ByteArray? = null
    private var cursor = 0
    private var end = 0
    private var waiting: SyncFuture<Unit>? = null
    private var completed: Result<Unit>? = null
    private var atEnd = false
    private var closed = false
    private var active = false
    private var consumed = 0L

    override val position: Int get() = consumed.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    init {
        val parse: suspend () -> Unit = { decode(this, output) }
        parse.startCoroutine(object : Continuation<Unit> {
            override val context = emptyContext
            override fun resumeWith(result: Result<Unit>) {
                completed = result
            }
        })
    }

    private suspend fun awaitInput(): Boolean {
        if (cursor < end) return true
        if (atEnd) return false
        Coroutines.sync { waiting = it }
        return cursor < end
    }

    override suspend fun readOrEnd(): Int {
        if (!awaitInput()) return -1
        consumed++
        return checkNotNull(bytes)[cursor++].toUByte().toInt()
    }

    override suspend fun consume(block: (ByteArray, Int, Int) -> Int): Boolean {
        if (!awaitInput()) return false
        val count = block(checkNotNull(bytes), cursor, end)
        cursor += count
        consumed += count
        return true
    }

    override suspend fun copyTo(output: CompressionDecodeOutput, count: Int) {
        var pending = count
        while (pending > 0) {
            if (!awaitInput()) throw CompressionException.TruncatedInput("Truncated compressed data", position)
            val size = minOf(pending, end - cursor)
            output.write(checkNotNull(bytes), cursor, size)
            cursor += size
            consumed += size
            pending -= size
        }
    }

    private fun resumeParser() {
        val next = waiting
        waiting = null
        next?.send()
        completed?.getOrThrow()
        output.emit()
    }

    override fun update(data: ByteArray, start: Int, end: Int) {
        check(!closed && !active) { "Decompression session is unavailable" }
        if (start !in 0 .. end || end > data.size) throw CompressionException.InvalidArgument("Invalid source range")
        if (start == end) return
        active = true
        bytes = data
        cursor = start
        this.end = end

        try {
            resumeParser()
        }
        catch (failure: Throwable) {
            closed = true
            abortParser()
            throw failure
        }
        finally {
            bytes = null
            cursor = 0
            this.end = 0
            active = false
        }
    }

    override fun finish() {
        check(!closed && !active) { "Decompression session is unavailable" }
        closed = true
        atEnd = true
        resumeParser()
        check(completed != null)
    }

    override fun close() {
        check(!active) { "Decompression session is active" }
        closed = true
        abortParser()
    }

    private fun abortParser() {
        val next = waiting ?: return
        waiting = null
        next.cancel()
    }
}
