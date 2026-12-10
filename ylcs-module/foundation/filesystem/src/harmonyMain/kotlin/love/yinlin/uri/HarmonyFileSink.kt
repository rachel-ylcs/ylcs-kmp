package love.yinlin.uri

import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.readByteArray
import love.yinlin.platform.harmony.core.HarmonyFileDescriptor

internal class HarmonyFileSink(private val descriptor: HarmonyFileDescriptor) : RawSink {
    override fun write(source: Buffer, byteCount: Long) {
        check(descriptor.isOpen) { "Sink is closed" }
        require(byteCount in 0L .. source.size)
        var remaining = byteCount
        while (remaining > 0L) {
            val bytes = source.readByteArray(minOf(remaining, 8192L).toInt())
            descriptor.writeFully(bytes)
            remaining -= bytes.size
        }
    }

    override fun flush() {
        check(descriptor.isOpen) { "Sink is closed" }
    }

    override fun close() = descriptor.close()
}
