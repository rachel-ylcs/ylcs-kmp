package love.yinlin.foundation.compression

import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

internal actual fun platformDeflateEncoder(): RawDeflateEngine? = JvmDeflateEncoder()

internal actual fun platformDeflateDecoder(inputSize: Int?): RawDeflateEngine? =
    if (inputSize != null && inputSize <= 1024) null else JvmDeflateDecoder()

internal actual val hasPlatformDeflate: Boolean = true

private class JvmDeflateEncoder : RawDeflateEngine {
    private val buffer = ByteArray(8192)
    private val deflater = Deflater(Deflater.BEST_SPEED, true)
    override val finished: Boolean get() = deflater.finished()

    override fun process(data: ByteArray, start: Int, end: Int, destination: CompressionOutput?, write: (ByteArray, Int) -> Unit, flush: DeflateFlush): Int {
        val mode = if (flush == DeflateFlush.SYNC) Deflater.SYNC_FLUSH else Deflater.NO_FLUSH
        deflater.setInput(data, start, end - start)
        if (flush == DeflateFlush.FINISH) deflater.finish()
        try {
            do {
                val full = writeDeflateOutput(buffer, destination, write) { bytes, offset, space -> deflater.deflate(bytes, offset, space, mode) }
            } while (!finished && (!deflater.needsInput() || full || flush == DeflateFlush.FINISH))
        }
        finally {
            deflater.setInput(EMPTY)
        }
        return end - start
    }

    override fun close() = deflater.end()
}

private class JvmDeflateDecoder : RawDeflateEngine {
    private val buffer = ByteArray(8192)
    private val inflater = Inflater(true)
    override val finished: Boolean get() = inflater.finished()

    override fun process(data: ByteArray, start: Int, end: Int, destination: CompressionOutput?, write: (ByteArray, Int) -> Unit, flush: DeflateFlush): Int {
        inflater.setInput(data, start, end - start)
        try {
            do {
                var produced = 0
                writeDeflateOutput(buffer, destination, write) { bytes, offset, space ->
                    inflater.inflate(bytes, offset, space).also { produced = it }
                }
                if (produced == 0 && !finished && !inflater.needsInput()) throw CompressionInvalidDataException("Invalid Deflate data")
            } while (!finished && produced != 0)
            return end - start - inflater.remaining
        }
        catch (failure: DataFormatException) {
            throw CompressionInvalidDataException("Invalid Deflate data").apply { initCause(failure) }
        }
        finally {
            inflater.setInput(EMPTY)
        }
    }

    override fun close() = inflater.end()
}

private val EMPTY: ByteArray = []
