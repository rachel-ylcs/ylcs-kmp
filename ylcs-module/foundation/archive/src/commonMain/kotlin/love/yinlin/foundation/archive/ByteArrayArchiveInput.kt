package love.yinlin.foundation.archive

/** 借用 [bytes]，读取期间调用方需要保持内容稳定。 */
class ByteArrayArchiveInput(internal val bytes: ByteArray) : ArchiveInput {
    override val size: Long get() = bytes.size.toLong()

    override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        if (start == end) return 0
        if (position >= size) return -1
        val count = minOf(size - position, (end - start).toLong()).toInt()
        val offset = position.toInt()
        bytes.copyInto(destination, start, offset, offset + count)
        return count
    }
}
