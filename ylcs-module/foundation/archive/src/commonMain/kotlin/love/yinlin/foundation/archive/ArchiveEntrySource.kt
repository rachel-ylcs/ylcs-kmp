package love.yinlin.foundation.archive

import kotlinx.io.Buffer
import kotlinx.io.RawSource

internal class ArchiveEntrySource(
    private val cursor: ArchiveReadCursor,
    size: Long,
    private val consumed: (Int) -> Unit = {},
) : RawSource {
    private val bytes = ByteArray(8192)
    private var remaining = size
    private var closed = false

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(!closed) { "Entry source is closed" }
        require(byteCount >= 0)
        if (byteCount == 0L) return 0
        if (remaining == 0L) return -1
        val count = cursor.read(bytes, 0, minOf(remaining, byteCount, bytes.size.toLong()).toInt())
        if (count <= 0) throw ArchiveException("Truncated archive entry at byte ${cursor.position}")
        remaining -= count
        consumed(count)
        sink.write(bytes, 0, count)
        return count.toLong()
    }

    override fun close() {
        closed = true
    }
}
