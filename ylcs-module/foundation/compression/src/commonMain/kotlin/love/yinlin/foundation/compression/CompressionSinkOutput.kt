package love.yinlin.foundation.compression

import kotlinx.io.Sink

internal class CompressionSinkOutput(
    private val sink: Sink,
    private val limit: Int? = null,
    keepHistory: Boolean = false,
) : CompressionDecodeOutput {
    private val buffer = ByteArray(8192)
    private val history = ByteArray(if (keepHistory) 32768 else 0)
    private var checksum: ((ByteArray, Int, Int) -> Unit)? = null
    private var buffered = 0

    private var total = 0L
    override val size: Int get() = total.toInt()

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
        if (history.isNotEmpty()) {
            for (index in offset ..< offset + count) append(data[index])
        }
        else {
            var cursor = offset
            val end = offset + count
            while (cursor < end) {
                val copied = minOf(buffer.size - buffered, end - cursor)
                data.copyInto(buffer, buffered, cursor, cursor + copied)
                buffered += copied
                total += copied
                cursor += copied
                if (buffered == buffer.size) emit()
            }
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
