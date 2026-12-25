package love.yinlin.compose.image.animated

import love.yinlin.bit.bitMask
import love.yinlin.io.ByteArrayIO

internal class GifCodeReader(bytes: ByteArray, private var offset: Int) {
    private val input = ByteArrayIO(bytes)
    private var remaining = 0
    private var buffer = 0
    private var bitCount = 0
    private var ended = false

    fun code(bits: Int): Int {
        while (bitCount < bits) {
            if (ended || offset >= input.size) return -1
            if (remaining == 0) {
                remaining = input.readUByte(offset++).toInt()
                if (remaining == 0) {
                    ended = true
                    return -1
                }
            }
            require(offset < input.size)
            buffer = buffer or (input.readUByte(offset++).toInt() shl bitCount)
            remaining--
            bitCount += 8
        }
        val value = buffer and bits.bitMask
        buffer = buffer ushr bits
        bitCount -= bits
        return value
    }
}
