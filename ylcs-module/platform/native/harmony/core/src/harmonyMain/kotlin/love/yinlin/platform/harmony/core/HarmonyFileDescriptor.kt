@file:OptIn(ExperimentalForeignApi::class)

package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.io.IOException
import platform.harmony.posix.*

class HarmonyFileDescriptor private constructor(private var descriptor: Int) : AutoCloseable {
    val isOpen: Boolean get() = descriptor >= 0

    fun read(bytes: ByteArray, offset: Int = 0, count: Int = bytes.size - offset): Int {
        check(isOpen) { "File descriptor is closed" }
        require(offset in 0 .. bytes.size && count in 0 .. (bytes.size - offset))

        if (count == 0) return 0

        return bytes.usePinned { pinned ->
            while (true) {
                val size = read(descriptor, pinned.addressOf(offset), count.toULong())
                if (size >= 0L) return@usePinned size.toInt()
                val error = posixErrno()
                if (error != EINTR) throw IOException("Cannot read file descriptor: errno=$error")
            }
            error("Unreachable")
        }
    }

    fun writeFully(bytes: ByteArray, offset: Int = 0, count: Int = bytes.size - offset) {
        check(isOpen) { "File descriptor is closed" }
        require(offset in 0 .. bytes.size && count in 0 .. (bytes.size - offset))

        if (count == 0) return

        bytes.usePinned { pinned ->
            var written = 0
            while (written < count) {
                val size = write(descriptor, pinned.addressOf(offset + written), (count - written).toULong())
                if (size > 0L) written += size.toInt()
                else {
                    val error = posixErrno()
                    if (size == 0L || error != EINTR) throw IOException("Cannot write file descriptor: errno=$error")
                }
            }
        }
    }

    override fun close() {
        val owned = descriptor
        descriptor = -1
        if (owned >= 0 && close(owned) != 0) throw IOException("Cannot close file descriptor: errno=${posixErrno()}")
    }

    companion object {
        fun duplicate(descriptor: Int): HarmonyFileDescriptor {
            val duplicate = fcntl(descriptor, F_DUPFD_CLOEXEC, 0)
            if (duplicate < 0) throw IOException("Cannot duplicate file descriptor: errno=${posixErrno()}")
            return HarmonyFileDescriptor(duplicate)
        }
    }
}
