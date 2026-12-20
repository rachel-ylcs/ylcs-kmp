package love.yinlin.compose.image.decoder

import love.yinlin.bit.bitMask

internal class GifCodeReader(private val bytes: ByteArray, private var offset: Int) {
    private var remaining = 0
    private var buffer = 0
    private var bitCount = 0
    private var ended = false

    fun code(bits: Int): Int {
        while (bitCount < bits) {
            if (ended || offset >= bytes.size) return -1
            if (remaining == 0) {
                remaining = bytes[offset++].toUByte().toInt()
                if (remaining == 0) {
                    ended = true
                    return -1
                }
            }
            require(offset < bytes.size)
            buffer = buffer or (bytes[offset++].toUByte().toInt() shl bitCount)
            remaining--
            bitCount += 8
        }
        val value = buffer and bits.bitMask
        buffer = buffer ushr bits
        bitCount -= bits
        return value
    }
}
