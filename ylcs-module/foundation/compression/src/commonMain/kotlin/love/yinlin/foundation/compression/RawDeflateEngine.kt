package love.yinlin.foundation.compression

internal interface RawDeflateEngine : AutoCloseable {
    val finished: Boolean

    // Delivers all available output and returns the number of input bytes consumed.
    fun process(data: ByteArray, start: Int, end: Int, output: CompressionWriter, flush: DeflateFlush = DeflateFlush.NONE): Int
}

internal enum class DeflateFlush { NONE, SYNC, FINISH }

internal expect fun platformDeflateEncoder(): RawDeflateEngine?

internal expect fun platformDeflateDecoder(inputSize: Int?): RawDeflateEngine?

internal expect val hasPlatformDeflate: Boolean

// Returns whether the backend filled the output range and may have more buffered bytes.
internal inline fun CompressionWriter.writeDeflateOutput(
    scratch: ByteArray,
    produce: (ByteArray, Int, Int) -> Int,
): Boolean {
    if (this is CompressionOutput) {
        val available = availableForDeflate()
        if (available > 0) {
            val count = produce(bytes, position, available)
            commitDeflate(count)
            return count == available
        }
        val count = produce(scratch, 0, 1)
        if (count > 0) write(scratch, 0, count)
        return false
    }
    val count = produce(scratch, 0, scratch.size)
    if (count > 0) write(scratch, 0, count)
    return count == scratch.size
}
