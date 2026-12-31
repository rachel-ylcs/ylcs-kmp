package love.yinlin.foundation.compression.deflate

import java.util.zip.DataFormatException
import java.util.zip.Inflater
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionOutput

internal class JvmDeflateDecoder : RawDeflateEngine() {
    private val buffer = ByteArray(8192)
    private val inflater = Inflater(true)
    override val finished: Boolean get() = inflater.finished()

    override fun process(data: ByteArray, start: Int, end: Int, destination: CompressionOutput?, write: (ByteArray, Int) -> Unit, flush: Deflate.Flush): Int {
        inflater.setInput(data, start, end - start)

        try {
            do {
                var produced = 0
                writeDeflateOutput(buffer, destination, write) { bytes, offset, space ->
                    inflater.inflate(bytes, offset, space).also { produced = it }
                }
                if (produced == 0 && !finished && !inflater.needsInput()) throw CompressionException.InvalidData("Invalid Deflate data")
            } while (!finished && produced != 0)
            return end - start - inflater.remaining
        }
        catch (failure: DataFormatException) {
            throw CompressionException.InvalidData("Invalid Deflate data").apply { initCause(failure) }
        }
        finally {
            inflater.setInput([])
        }
    }

    override fun close() = inflater.end()
}
