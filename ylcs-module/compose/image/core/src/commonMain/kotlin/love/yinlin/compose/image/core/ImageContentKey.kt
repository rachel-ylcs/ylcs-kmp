package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

@Stable
object ImageContentKey {
    private fun readTail(input: ByteArrayIO, start: Int): Int {
        val remaining = input.size - start
        if (remaining >= Int.SIZE_BYTES) return input.readInt(start, Endian.LITTLE)

        var word = 0
        for (offset in 0 ..< remaining) {
            word = word or (input.readUByte(start + offset).toInt() shl (offset * 8))
        }
        return word
    }

    private fun mix(value: Int): Int {
        var result = value
        result = (result xor (result ushr 16)) * 0x85ebca6b.toInt()
        result = (result xor (result ushr 13)) * 0xc2b2ae35.toInt()
        return result xor (result ushr 16)
    }

    fun hash(value: String): String = hash(value.encodeToByteArray())

    fun hash(value: ByteArray): String {
        val c1 = 0x239b961b
        val c2 = 0xab0e9789.toInt()
        val c3 = 0x38b34ae5
        val c4 = 0xa1e38b93.toInt()
        var h1 = 0
        var h2 = 0
        var h3 = 0
        var h4 = 0
        val input = ByteArrayIO(value)
        val blockEnd = value.size / 16 * 16

        for (index in 0 ..< blockEnd step 16) {
            h1 = h1 xor ((input.readInt(index, Endian.LITTLE) * c1).rotateLeft(15) * c2)
            h1 = (h1.rotateLeft(19) + h2) * 5 + 0x561ccd1b

            h2 = h2 xor ((input.readInt(index + 4, Endian.LITTLE) * c2).rotateLeft(16) * c3)
            h2 = (h2.rotateLeft(17) + h3) * 5 + 0x0bcaa747

            h3 = h3 xor ((input.readInt(index + 8, Endian.LITTLE) * c3).rotateLeft(17) * c4)
            h3 = (h3.rotateLeft(15) + h4) * 5 + 0x96cd1c35.toInt()

            h4 = h4 xor ((input.readInt(index + 12, Endian.LITTLE) * c4).rotateLeft(18) * c1)
            h4 = (h4.rotateLeft(13) + h1) * 5 + 0x32ac3b17
        }

        val remaining = value.size - blockEnd
        if (remaining > 12) h4 = h4 xor ((readTail(input, blockEnd + 12) * c4).rotateLeft(18) * c1)
        if (remaining > 8) h3 = h3 xor ((readTail(input, blockEnd + 8) * c3).rotateLeft(17) * c4)
        if (remaining > 4) h2 = h2 xor ((readTail(input, blockEnd + 4) * c2).rotateLeft(16) * c3)
        if (remaining > 0) h1 = h1 xor ((readTail(input, blockEnd) * c1).rotateLeft(15) * c2)

        h1 = h1 xor value.size
        h2 = h2 xor value.size
        h3 = h3 xor value.size
        h4 = h4 xor value.size
        h1 += h2 + h3 + h4
        h2 += h1
        h3 += h1
        h4 += h1

        h1 = mix(h1)
        h2 = mix(h2)
        h3 = mix(h3)
        h4 = mix(h4)
        h1 += h2 + h3 + h4
        h2 += h1
        h3 += h1

        return ByteArrayIO(12).write {
            writeInt(0, h1, Endian.LITTLE)
            writeInt(4, h2, Endian.LITTLE)
            writeInt(8, h3, Endian.LITTLE)
        }.toHexString()
    }
}
