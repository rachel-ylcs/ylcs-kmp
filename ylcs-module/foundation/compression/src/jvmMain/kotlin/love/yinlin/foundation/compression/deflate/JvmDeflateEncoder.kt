package love.yinlin.foundation.compression.deflate

import java.util.zip.Deflater
import love.yinlin.exception.cleaning
import love.yinlin.foundation.compression.CompressionOutput

internal class JvmDeflateEncoder : RawDeflateEngine() {
    private val buffer = ByteArray(8192)
    private val deflater = Deflater(Deflater.BEST_SPEED, true)
    override val finished: Boolean get() = deflater.finished()

    override fun process(data: ByteArray, start: Int, end: Int, destination: CompressionOutput?, write: (ByteArray, Int) -> Unit, flush: Deflate.Flush): Int {
        val mode = if (flush == Deflate.Flush.SYNC) Deflater.SYNC_FLUSH else Deflater.NO_FLUSH
        deflater.setInput(data, start, end - start)

        if (flush == Deflate.Flush.FINISH) deflater.finish()

        cleaning({
            do {
                val full = writeDeflateOutput(buffer, destination, write) { bytes, offset, space -> deflater.deflate(bytes, offset, space, mode) }
            } while (!finished && (!deflater.needsInput() || full || flush == Deflate.Flush.FINISH))
        }) {
            deflater.setInput([])
        }

        return end - start
    }

    override fun close() = deflater.end()
}
