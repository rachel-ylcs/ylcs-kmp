package love.yinlin.foundation.archive

interface ArchiveInput {
    val size: Long

    /**
     * 从 [position] 读取至 [destination] 的 [start, end) 范围，允许短读
     *
     * 空范围返回 0。非空范围读取到末尾时返回 -1，否则至少返回一个字节
     */
    fun readAt(position: Long, destination: ByteArray, start: Int = 0, end: Int = destination.size): Int
}
