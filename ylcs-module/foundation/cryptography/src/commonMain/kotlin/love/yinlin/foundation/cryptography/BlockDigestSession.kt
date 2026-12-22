package love.yinlin.foundation.cryptography

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal abstract class BlockDigestSession(private val endian: Endian) : DigestSession<ByteArray, ByteArray>() {
    private val tail = ByteArray(64)
    private var buffered = 0
    private var totalBytes = 0L

    override fun sizeOf(data: ByteArray): Int = data.size

    override fun absorb(data: ByteArray, start: Int, end: Int) {
        totalBytes += end - start
        var cursor = start
        while (cursor < end) {
            if (buffered == 0 && end - cursor >= tail.size) {
                compress(data, cursor)
                cursor += tail.size
            }
            else {
                val count = minOf(tail.size - buffered, end - cursor)
                data.copyInto(tail, buffered, cursor, cursor + count)
                buffered += count
                cursor += count
                if (buffered == tail.size) {
                    compress(tail, 0)
                    buffered = 0
                }
            }
        }
    }

    final override fun result(): ByteArray {
        tail[buffered++] = 0x80.toByte()
        tail.fill(0, buffered)
        if (buffered > 56) {
            compress(tail, 0)
            tail.fill(0)
        }
        ByteArrayIO(tail).writeLong(56, totalBytes shl 3, endian)
        compress(tail, 0)
        return digestBytes()
    }

    override fun clear() {
        tail.fill(0)
        buffered = 0
        totalBytes = 0
    }

    protected abstract fun compress(data: ByteArray, offset: Int)
    protected abstract fun digestBytes(): ByteArray
}
