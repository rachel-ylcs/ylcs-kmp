package love.yinlin.foundation.fs

import java.nio.ByteBuffer

actual class PositionalFileReader actual constructor(file: File) : AutoCloseable {
    private val channel = (file as? JvmFile)?.openInputStream()?.channel

    actual val supported: Boolean = channel != null

    actual fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        return if (start == end) 0 else checkNotNull(channel).read(ByteBuffer.wrap(destination, start, end - start), position)
    }

    actual override fun close() {
        channel?.close()
    }
}
