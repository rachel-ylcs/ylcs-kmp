package love.yinlin.compose.image.core

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

object ImageContentKey {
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

        val tail = IntArray(4)
        for (index in blockEnd ..< value.size) {
            val offset = index - blockEnd
            tail[offset / 4] = tail[offset / 4] xor (value[index].toUByte().toInt() shl (offset % 4 * 8))
        }

        val remaining = value.size - blockEnd
        if (remaining > 12) h4 = h4 xor ((tail[3] * c4).rotateLeft(18) * c1)
        if (remaining > 8) h3 = h3 xor ((tail[2] * c3).rotateLeft(17) * c4)
        if (remaining > 4) h2 = h2 xor ((tail[1] * c2).rotateLeft(16) * c3)
        if (remaining > 0) h1 = h1 xor ((tail[0] * c1).rotateLeft(15) * c2)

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
