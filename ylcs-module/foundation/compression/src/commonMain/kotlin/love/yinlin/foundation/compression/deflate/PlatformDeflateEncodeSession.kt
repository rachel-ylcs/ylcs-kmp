package love.yinlin.foundation.compression.deflate

import kotlinx.io.Sink
import love.yinlin.foundation.compression.CompressionEncodeSession

internal class PlatformDeflateEncodeSession(
    output: Sink,
    private val engine: RawDeflateEngine,
    private val writeHeader: (Sink) -> Unit,
    private val updateChecksum: (ByteArray, Int, Int) -> Unit,
    private val writeTrailer: (Sink, Int) -> Unit,
) : CompressionEncodeSession(output) {
    private var started = false
    private var size = 0
    private var buffered = 0

    private fun start() {
        if (!started) {
            writeHeader(output)
            started = true
        }
    }

    override fun encode(data: ByteArray, start: Int, end: Int) {
        start()
        updateChecksum(data, start, end)
        size += end - start
        var position = start

        while (position < end) {
            val count = minOf(end - position, 65535 - buffered)
            buffered += count
            val flush = if (buffered == 65535) Deflate.Flush.SYNC else Deflate.Flush.NONE
            check(engine.process(data, position, position + count, output, flush) == count)
            if (flush == Deflate.Flush.SYNC) buffered = 0
            position += count
        }
    }

    override fun complete() {
        start()
        engine.process([], 0, 0, output, Deflate.Flush.FINISH)
        check(engine.finished)
        writeTrailer(output, size)
    }

    override fun release() = engine.close()
}
