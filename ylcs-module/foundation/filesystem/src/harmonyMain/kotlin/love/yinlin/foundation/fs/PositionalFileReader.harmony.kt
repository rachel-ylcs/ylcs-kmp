@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.fs

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.harmony.posix.*

actual class PositionalFileReader actual constructor(file: File) : AutoCloseable {
    private var fd: Int = open(file.path, O_RDONLY)

    init {
        if (fd < 0) throw IOException("Cannot open file for positional reading: errno=${posixErrno()}")
    }

    actual val supported: Boolean = true

    actual fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        check(fd >= 0) { "File reader is closed" }
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        if (start == end) return 0

        return destination.usePinned {
            var count: Long
            do {
                count = pread(fd, it.addressOf(start), (end - start).toULong(), position)
            } while (count < 0 && posixErrno() == EINTR)
            if (count < 0) throw IOException("Cannot read file at position $position: errno=${posixErrno()}")
            if (count == 0L) -1 else count.toInt()
        }
    }

    actual override fun close() {
        if (fd >= 0) {
            val handle = fd
            fd = -1
            close(handle)
        }
    }
}
