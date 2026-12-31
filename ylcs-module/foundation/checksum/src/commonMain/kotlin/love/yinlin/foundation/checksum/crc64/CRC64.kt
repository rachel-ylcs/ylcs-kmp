package love.yinlin.foundation.checksum.crc64

import love.yinlin.foundation.checksum.Checksum

/**
 * CRC-64（ECMA-182，反射实现，init/xorout = ~0）
 */
class CRC64 : Checksum<Long>() {
    companion {
        private const val POLY = -3932672073523589310L

        private val TABLE: LongArray = LongArray(256) { index ->
            var value = index.toLong()
            repeat(8) {
                value = if (value and 1L != 0L) (value ushr 1) xor POLY else value ushr 1
            }
            value
        }
    }

    private var crc: Long = -1L

    override val value: Long get() = crc.inv()

    fun update(v: Byte): CRC64 {
        crc = TABLE[((crc xor v.toLong()) and 0xFFL).toInt()] xor (crc ushr 8)
        return this
    }

    fun update(vararg arr: Byte): CRC64 {
        for (v in arr) update(v)
        return this
    }

    override fun update(data: ByteArray, start: Int, end: Int): CRC64 {
        if (start !in 0 .. end || end > data.size) {
            throw IndexOutOfBoundsException("Invalid range [$start, $end) for array of size ${data.size}")
        }
        var result = crc
        for (index in start ..< end) {
            result = TABLE[((result xor data[index].toLong()) and 0xFFL).toInt()] xor (result ushr 8)
        }
        crc = result
        return this
    }

    override fun reset(): Long {
        val result = crc.inv()
        crc = -1L
        return result
    }
}
