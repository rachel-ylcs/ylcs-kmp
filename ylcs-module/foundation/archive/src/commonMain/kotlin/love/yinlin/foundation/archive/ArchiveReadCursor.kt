package love.yinlin.foundation.archive

import kotlinx.io.Buffer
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
    private var scratch: ByteArray? = null

    fun read(bytes: ByteArray, start: Int, end: Int): Int {
        val count = if (indexed != null) indexed.readAt(position, bytes, start, end)
        else checkNotNull(sequential).readAtMostTo(bytes, start, end)
        if (count > 0) position += count
        return count
    }

    fun read(sink: Buffer, byteCount: Long): Int {
        val maximum = minOf(byteCount, 8192L).toInt()
        val count = when {
            sequential != null -> sequential.readAtMostTo(sink, maximum.toLong()).toInt()
            indexed is ByteArrayArchiveInput -> {
                if (position >= indexed.size) return -1
                val length = minOf(indexed.size - position, maximum.toLong()).toInt()
                val offset = position.toInt()
                sink.write(indexed.bytes, offset, offset + length)
                length
            }
            else -> {
                val bytes = scratch ?: ByteArray(8192).also { scratch = it }
                val read = checkNotNull(indexed).readAt(position, bytes, 0, maximum)
                if (read > 0) sink.write(bytes, 0, read)
                read
            }
        }
        if (count > 0) position += count
        return count
    }

    fun readExact(size: Int): ByteArray = ByteArray(size).also(::readExact)

    fun readExact(bytes: ByteArray) {
        var cursor = 0
        while (cursor < bytes.size) {
            val count = read(bytes, cursor, bytes.size)
            if (count <= 0) throw ArchiveException("Truncated archive at byte $position")
            cursor += count
        }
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
