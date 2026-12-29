package love.yinlin.foundation.fs

actual class PositionalFileReader actual constructor(file: File) : AutoCloseable {
    actual val supported: Boolean = false
    actual fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int = 0
    actual override fun close() { }
}
