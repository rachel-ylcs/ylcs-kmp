package love.yinlin.foundation.archive

import kotlinx.io.EOFException
import kotlinx.io.Source

internal class ArchiveReadCursor private constructor(
    private val indexed: ArchiveInput?,
    private val sequential: Source?,
    start: Long,
) {
    constructor(input: ArchiveInput, start: Long = 0) : this(input, null, start)
    constructor(input: Source) : this(null, input, 0)

    var position: Long = start
        private set

    fun read(bytes: ByteArray, start: Int, end: Int): Int {
        val count = if (indexed != null) indexed.readAt(position, bytes, start, end)
        else checkNotNull(sequential).readAtMostTo(bytes, start, end)
        if (count > 0) position += count
        return count
    }

    fun readExact(size: Int): ByteArray {
        val bytes = ByteArray(size)
        var cursor = 0
        while (cursor < size) {
            val count = read(bytes, cursor, size)
            if (count <= 0) throw ArchiveException("Truncated archive at byte $position")
            cursor += count
        }
        return bytes
    }

    fun skip(count: Long) {
        if (count < 0 || count > Long.MAX_VALUE - position) throw ArchiveException("Invalid archive offset")
        if (indexed != null) {
            if (count > indexed.size - position) throw ArchiveException("Truncated archive at byte $position")
        }
        else {
            try {
                checkNotNull(sequential).skip(count)
            }
            catch (failure: EOFException) {
                throw ArchiveException("Truncated archive at byte $position", failure)
            }
        }
        position += count
    }
}
