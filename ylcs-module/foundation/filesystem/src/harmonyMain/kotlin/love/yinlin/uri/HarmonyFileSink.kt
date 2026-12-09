package love.yinlin.uri

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSink
import kotlinx.io.readByteArray
import platform.harmony.posix.close
import platform.harmony.posix.EINTR
import platform.harmony.posix.posixErrno
import platform.harmony.posix.write

@OptIn(ExperimentalForeignApi::class)
internal class HarmonyFileSink(private var fd: Int) : RawSink {
    override fun write(source: Buffer, byteCount: Long) {
        check(fd >= 0) { "Sink is closed" }
        require(byteCount in 0L .. source.size)
        var remaining = byteCount
        while (remaining > 0L) {
            val bytes = source.readByteArray(minOf(remaining, 8192L).toInt())
            bytes.usePinned { pinned ->
                var offset = 0
                while (offset < bytes.size) {
                    val count = write(fd, pinned.addressOf(offset), (bytes.size - offset).toULong())
                    if (count > 0) offset += count.toInt()
                    else {
                        val error = posixErrno()
                        if (count == 0L || error != EINTR) throw IOException("Cannot write the OpenHarmony file: errno=$error")
                    }
                }
            }
            remaining -= bytes.size
        }
    }

    override fun flush() {
        check(fd >= 0) { "Sink is closed" }
    }

    override fun close() {
        val descriptor = fd
        fd = -1
        if (descriptor >= 0 && close(descriptor) != 0) throw IOException("Cannot close the OpenHarmony file: errno=${posixErrno()}")
    }
}
