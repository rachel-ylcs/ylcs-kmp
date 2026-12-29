package love.yinlin.foundation.compression

import kotlinx.io.Sink

internal class CompressionSinkOutput(
    private val sink: Sink,
    private val limit: Int? = null,
) : CompressionDecodeOutput {
    private val buffer = ByteArray(8192)
    private var history: ByteArray = []
    private var checksum: ((ByteArray, Int, Int) -> Unit)? = null
    private var buffered = 0

    private var total = 0L
    override val size: Int get() = total.toInt()

    fun keepDeflateHistory() {
        if (history.isEmpty()) history = ByteArray(32768)
    }

    private fun checkSpace(count: Int) {
        if (limit != null && count > limit - total) throw CompressionOutputLimitExceededException("Output exceeds the configured limit")
    }

    private fun append(value: Byte) {
        if (history.isNotEmpty()) history[size and 32767] = value
        total++
        buffer[buffered++] = value
        if (buffered == buffer.size) emit()
    }

    override fun writeByte(value: Int) {
        checkSpace(1)
        append(value.toByte())
    }

    override fun write(data: ByteArray, offset: Int, count: Int) {
        checkSpace(count)
        if (history.isEmpty() && count >= buffer.size) {
            emit()
            checksum?.invoke(data, offset, offset + count)
            sink.write(data, offset, offset + count)
            total += count
            return
        }
        var cursor = offset
        val end = offset + count
        while (cursor < end) {
            val copied = minOf(buffer.size - buffered, end - cursor)
            if (history.isNotEmpty()) {
                val at = size and 32767
                val first = minOf(copied, history.size - at)
                data.copyInto(history, at, cursor, cursor + first)
                if (first < copied) data.copyInto(history, 0, cursor + first, cursor + copied)
            }
            data.copyInto(buffer, buffered, cursor, cursor + copied)
            buffered += copied
            total += copied
            cursor += copied
            if (buffered == buffer.size) emit()
        }
    }

    override fun fill(value: Int, count: Int) {
        checkSpace(count)
        repeat(count) { append(value.toByte()) }
    }

    override fun copyMatch(distance: Int, count: Int, historyStart: Int) {
        if (distance <= 0 || distance > minOf(size - historyStart, history.size)) {
            throw CompressionInvalidDataException("Invalid match distance")
        }
        checkSpace(count)
        repeat(count) { append(history[(size - distance) and 32767]) }
    }

    override fun startChecksum(update: (ByteArray, Int, Int) -> Unit) {
        emit()
        checksum = update
    }

    override fun finishChecksum() {
        emit()
        checksum = null
    }

    fun emit() {
        if (buffered > 0) {
            checksum?.invoke(buffer, 0, buffered)
            sink.write(buffer, 0, buffered)
            buffered = 0
        }
    }
}
