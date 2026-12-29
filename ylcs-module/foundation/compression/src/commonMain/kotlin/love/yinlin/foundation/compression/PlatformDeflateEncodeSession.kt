package love.yinlin.foundation.compression

internal class PlatformDeflateEncodeSession(
    output: CompressionSinkOutput,
    private val engine: RawDeflateEngine,
    private val writeHeader: (CompressionWriter) -> Unit,
    private val updateChecksum: (ByteArray, Int, Int) -> Unit,
    private val writeTrailer: (CompressionWriter, Int) -> Unit,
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
            val flush = if (buffered == 65535) DeflateFlush.SYNC else DeflateFlush.NONE
            check(engine.process(data, position, position + count, output, flush) == count)
            if (flush == DeflateFlush.SYNC) buffered = 0
            position += count
        }
    }

    override fun complete() {
        start()
        engine.process([], 0, 0, output, DeflateFlush.FINISH)
        check(engine.finished)
        writeTrailer(output, size)
    }

    override fun release() = engine.close()
}
