package love.yinlin.foundation.archive.zip

import kotlinx.io.Buffer
import kotlinx.io.RawSource
import love.yinlin.foundation.archive.ArchiveException
import love.yinlin.foundation.archive.ArchiveReadCursor
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.Deflate
import love.yinlin.foundation.checksum.CRC32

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

    private fun readContent(maximum: Int): Int {
        val session = decoder
        if (session == null) return if (compressed == 0L) -1 else fetch(maximum)
        while (decoded.size == 0L && !finished) {
            try {
                if (compressed > 0L) session.update(bytes, 0, fetch(1024))
                else {
                    session.finish()
                    finished = true
                }
            }
            catch (failure: CompressionException) {
                throw ArchiveException("Invalid ZIP Deflate data", failure)
            }
        }
        return decoded.readAtMostTo(bytes, 0, maximum)
    }

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(!closed) { "ZIP entry source is closed" }
        require(byteCount >= 0)
        if (byteCount == 0L) return 0
        try {
            val count = readContent(minOf(byteCount, bytes.size.toLong()).toInt())
            if (count < 0) {
                zipCheck(read == size && crc.value == expectedCrc, "ZIP entry size or CRC mismatch")
                return -1
            }
            crc.update(bytes, 0, count)
            read += count
            sink.write(bytes, 0, count)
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
