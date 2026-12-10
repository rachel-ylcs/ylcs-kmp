package love.yinlin.uri

import kotlinx.io.Buffer
import kotlinx.io.RawSource
import love.yinlin.extension.catching
import love.yinlin.platform.harmony.core.HarmonyFileDescriptor

internal class HarmonyFileSource(private val descriptor: HarmonyFileDescriptor) : RawSource {
    private val bytes = ByteArray(8192)

    override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
        check(descriptor.isOpen) { "Source is closed" }
        require(byteCount >= 0L)
        if (byteCount == 0L) return 0L
        val count = descriptor.read(bytes, count = minOf(byteCount, bytes.size.toLong()).toInt())
        if (count == 0) return -1L
        sink.write(bytes, 0, count)
        return count.toLong()
    }

    override fun close() {
        catching(descriptor::close)
    }
}
