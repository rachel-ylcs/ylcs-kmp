package love.yinlin.foundation.fs

expect class PositionalFileReader(file: File) : AutoCloseable {
    val supported: Boolean
    fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int
    override fun close()
}
