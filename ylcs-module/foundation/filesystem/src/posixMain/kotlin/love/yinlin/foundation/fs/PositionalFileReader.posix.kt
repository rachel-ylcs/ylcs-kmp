@file:OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)

package love.yinlin.foundation.fs

import kotlinx.cinterop.*
import kotlinx.io.IOException
import platform.posix.*

internal actual fun openNativePositionalReader(path: String): PositionalFileReader {
    val fd = open(path, O_RDONLY)
    if (fd < 0) throw IOException("Cannot open file for positional reading: errno=$errno")
    return PosixFileReader(fd)
}

private class PosixFileReader(private var fd: Int) : PositionalFileReader {
    override fun readAt(position: Long, destination: ByteArray, start: Int, end: Int): Int {
        check(fd >= 0) { "File reader is closed" }
        require(position >= 0 && start in 0 .. end && end <= destination.size)
        if (start == end) return 0
        return destination.usePinned {
            var count: Long
            do {
                count = pread(fd, it.addressOf(start), (end - start).convert(), position.convert()).toLong()
            } while (count < 0 && errno == EINTR)
            if (count < 0) throw IOException("Cannot read file at position $position: errno=$errno")
            if (count == 0L) -1 else count.toInt()
        }
    }

    override fun close() {
        if (fd >= 0) {
            val handle = fd
            fd = -1
            platform.posix.close(handle)
        }
    }
}
