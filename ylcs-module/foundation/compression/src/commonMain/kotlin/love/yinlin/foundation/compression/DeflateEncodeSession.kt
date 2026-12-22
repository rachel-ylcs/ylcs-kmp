package love.yinlin.foundation.compression

internal class DeflateEncodeSession(
    output: CompressionSinkOutput,
    private val deflate: Deflate,
    private val writeHeader: (CompressionWriter) -> Unit = {},
    private val updateChecksum: (ByteArray, Int, Int) -> Unit = { _, _, _ -> },
    private val writeTrailer: (CompressionWriter, Int) -> Unit = { _, _ -> },
) : CompressionEncodeSession(output) {
    private val blockSize = 65535
    private val windowSize = 32768
    private val buffer = ByteArray(windowSize + blockSize)
    private val bits = Deflate.DeflateBitWriter(output)
    private val table = IntArray(windowSize) { -1 }
    private val tokens = IntArray(blockSize)
    private var started = false
    private var size = 0
    private var buffered = 0
    private var history = 0

    private fun start() {
        if (!started) {
            writeHeader(output)
            started = true
        }
    }

    private fun writeBlock(final: Boolean) {
        val end = history + buffered
        deflate.encodeBlock(buffer, history, end, end, final, bits, table, tokens)
        if (!final) {
            history = minOf(end, windowSize)
            val shift = end - history
            buffer.copyInto(buffer, 0, shift, end)
            for (index in table.indices) table[index] = maxOf(-1, table[index] - shift)
        }
        buffered = 0
    }

    override fun encode(data: ByteArray, start: Int, end: Int) {
        start()
        updateChecksum(data, start, end)
        size += end - start
        var cursor = start
        while (cursor < end) {
            if (buffered == blockSize) writeBlock(false)
            val count = minOf(blockSize - buffered, end - cursor)
            data.copyInto(buffer, history + buffered, cursor, cursor + count)
            buffered += count
            cursor += count
        }
    }

    override fun complete() {
        start()
        writeBlock(true)
        bits.align()
        writeTrailer(output, size)
    }
}
