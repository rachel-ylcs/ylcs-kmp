package love.yinlin.foundation.archive.zip

import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.UnsafeIoApi
import kotlinx.io.unsafe.UnsafeBufferOperations
import love.yinlin.foundation.archive.ArchiveException
import love.yinlin.foundation.archive.ArchiveReadCursor
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.deflate.Deflate
import love.yinlin.foundation.checksum.crc32.CRC32

private const val DEFLATE_INPUT_CHUNK = 1024

internal class ZipEntrySource(
    private val cursor: ArchiveReadCursor,
    private var compressed: Long,
    private val size: Long,
    private val expectedCrc: Int,
    method: Int,
) : RawSource {
    private val decoded = Buffer()
    private val decoder = if (method == ZIP_DEFLATE) Deflate(size.toInt()).newDecompressor(decoded) else null
    private val bytes = ByteArray(8192)
    private var inputStart = 0
    private var inputEnd = 0
    private val crc = CRC32()
    private var read = 0L
    private var finished = false
    private var closed = false

    private fun fetch(maximum: Int): Int {
        val count = cursor.read(bytes, 0, minOf(maximum.toLong(), compressed).toInt())
        if (count <= 0) throw ArchiveException("Truncated ZIP entry content")
        compressed -= count
        return count
    }

    @OptIn(UnsafeIoApi::class)
    private fun readContent(sink: Buffer, maximum: Int): Int {
        val session = decoder
        if (session == null) {
            if (compressed == 0L) return -1
            val count = fetch(maximum)
            crc.update(bytes, 0, count)
            sink.write(bytes, 0, count)
            return count
        }
        while (decoded.size == 0L && !finished) {
            try {
                if (inputStart == inputEnd && compressed > 0L) {
                    // Keep the first read small for callers that only need a prefix.
                    inputEnd = fetch(if (inputEnd == 0) DEFLATE_INPUT_CHUNK else bytes.size)
                    inputStart = 0
                }
                if (inputStart < inputEnd) {
                    // Read ahead from the archive, but bound the amount of input
                    // that can expand into pending output in one decoder update.
                    val end = minOf(inputStart + DEFLATE_INPUT_CHUNK, inputEnd)
                    session.update(bytes, inputStart, end)
                    inputStart = end
                }
                else {
                    session.finish()
                    finished = true
                }
            }
            catch (failure: CompressionException) {
                throw ArchiveException("Invalid ZIP Deflate data", failure)
            }
        }
        if (decoded.size == 0L) return -1
        val count: Int
        val _ = UnsafeBufferOperations.readFromHead(decoded) { segment, start, end ->
            count = minOf(maximum, end - start)
            crc.update(segment, start, start + count)
            0
        }
        return decoded.readAtMostTo(sink, count.toLong()).toInt()
    }

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(!closed) { "ZIP entry source is closed" }
        require(byteCount >= 0)
        if (byteCount == 0L) return 0
        try {
            val count = readContent(sink, minOf(byteCount, bytes.size.toLong()).toInt())
            if (count < 0) {
                zipCheck(read == size && crc.value == expectedCrc, "ZIP entry size or CRC mismatch")
                return -1
            }
            read += count
            return count.toLong()
        }
        catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun close() {
        closed = true
        decoder?.close()
        decoded.clear()
    }
}
