package love.yinlin.foundation.compression.deflate

import kotlinx.io.Sink
import love.yinlin.foundation.compression.CompressionDecodeOutput
import love.yinlin.foundation.compression.CompressionOutput

internal abstract class RawDeflateEngine : AutoCloseable {
    abstract val finished: Boolean

    // Delivers all available output and returns the number of input bytes consumed.
    abstract fun process(
        data: ByteArray,
        start: Int,
        end: Int,
        destination: CompressionOutput?,
        write: (ByteArray, Int) -> Unit,
        flush: Deflate.Flush,
    ): Int

    fun process(
        data: ByteArray,
        start: Int,
        end: Int,
        output: Sink,
        flush: Deflate.Flush
    ): Int = process(
        data = data,
        start = start,
        end = end,
        destination = null,
        write = { bytes, count -> output.write(bytes, 0, count) },
        flush = flush
    )

    fun process(
        data: ByteArray,
        start: Int,
        end: Int,
        output: CompressionDecodeOutput,
        flush: Deflate.Flush = Deflate.Flush.NONE
    ): Int = process(
        data = data,
        start = start,
        end = end,
        destination = output as? CompressionOutput,
        write = { bytes, count -> output.write(bytes, 0, count) },
        flush = flush
    )

    companion {
        // Returns whether the backend filled the output range and may have more buffered bytes.
        internal inline fun writeDeflateOutput(
            scratch: ByteArray,
            destination: CompressionOutput?,
            write: (ByteArray, Int) -> Unit,
            produce: (ByteArray, Int, Int) -> Int,
        ): Boolean {
            if (destination != null) {
                val available = destination.availableForDeflate()
                if (available > 0) {
                    val count = produce(destination.bytes, destination.position, available)
                    destination.commitDeflate(count)
                    return count == available
                }
                val count = produce(scratch, 0, 1)
                if (count > 0) destination.write(scratch, 0, count)
                return false
            }
            val count = produce(scratch, 0, scratch.size)
            if (count > 0) write(scratch, count)
            return count == scratch.size
        }
    }
}
