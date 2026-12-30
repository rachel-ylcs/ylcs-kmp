package love.yinlin.foundation.compression

import kotlinx.io.Sink

internal interface RawDeflateEngine : AutoCloseable {
    val finished: Boolean

    // Delivers all available output and returns the number of input bytes consumed.
    fun process(
        data: ByteArray,
        start: Int,
        end: Int,
        destination: CompressionOutput?,
        write: (ByteArray, Int) -> Unit,
        flush: DeflateFlush,
    ): Int
}

internal fun RawDeflateEngine.process(data: ByteArray, start: Int, end: Int, output: Sink, flush: DeflateFlush): Int =
    process(data, start, end, null, { bytes, count -> output.write(bytes, 0, count) }, flush)

internal fun RawDeflateEngine.process(data: ByteArray, start: Int, end: Int, output: CompressionDecodeOutput, flush: DeflateFlush = DeflateFlush.NONE): Int =
    process(data, start, end, output as? CompressionOutput, { bytes, count -> output.write(bytes, 0, count) }, flush)

internal enum class DeflateFlush { NONE, SYNC, FINISH }

internal expect fun platformDeflateEncoder(): RawDeflateEngine?

internal expect fun platformDeflateDecoder(inputSize: Int?): RawDeflateEngine?

internal expect val hasPlatformDeflate: Boolean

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
