package love.yinlin.uri

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import platform.harmony.posix.EINTR
import platform.harmony.posix.close
import platform.harmony.posix.posixErrno
import platform.harmony.posix.read

@OptIn(ExperimentalForeignApi::class)
internal class HarmonyFileSource(private var fd: Int) : RawSource {
    private val bytes = ByteArray(8192)

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(fd >= 0) { "Source is closed" }
        require(byteCount >= 0L)
        if (byteCount == 0L) return 0L
        val wanted = minOf(byteCount, bytes.size.toLong()).toULong()
        while (true) {
            val count = bytes.usePinned { read(fd, it.addressOf(0), wanted) }
            if (count > 0) {
                sink.write(bytes, 0, count.toInt())
                return count
            }
            if (count == 0L) return -1L
            val error = posixErrno()
            if (error != EINTR) throw IOException("Cannot read the OpenHarmony file: errno=$error")
        }
    }

    override fun close() {
        val descriptor = fd
        fd = -1
        if (descriptor >= 0) close(descriptor)
    }
}
