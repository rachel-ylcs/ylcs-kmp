package love.yinlin.foundation.archive.zip

import love.yinlin.foundation.archive.ArchiveInput

internal class ZipDirectoryInput(
    private val input: ArchiveInput,
    directory: Long,
    override val size: Long,
    private val tailOffset: Long,
    private val tail: ByteArray,
) : ArchiveInput {
    private val window = ByteArray(minOf(tailOffset - directory, 16384L).toInt())
    private var windowOffset = directory
    private var windowSize = 0

    override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        if (start == end) return 0
        if (position >= size) return -1

        if (position >= tailOffset) {
            val count = minOf(size - position, (end - start).toLong()).toInt()
            val offset = (position - tailOffset).toInt()
            tail.copyInto(destination, start, offset, offset + count)
            return count
        }

        if (position !in windowOffset ..< windowOffset + windowSize) {
            windowOffset = position
            windowSize = maxOf(0, input.readAt(position, window, 0, minOf(tailOffset - position, window.size.toLong()).toInt()))
            if (windowSize == 0) return -1
        }

        val offset = (position - windowOffset).toInt()
        val count = minOf(end - start, windowSize - offset)
        window.copyInto(destination, start, offset, offset + count)
        return count
    }
}
