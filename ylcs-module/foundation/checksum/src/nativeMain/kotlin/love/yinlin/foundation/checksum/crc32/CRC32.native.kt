package love.yinlin.foundation.checksum.crc32

import kotlinx.cinterop.*
import love.yinlin.foundation.checksum.Checksum
import platform.zlib.crc32

actual class CRC32 : Checksum<Int>() {
    companion {
        private const val POLY: Int = -306674912 // 0xEDB88320

        private const val NATIVE_THRESHOLD: Int = 32

        private val TABLE: IntArray = IntArray(256) { index ->
            var value = index
            repeat(8) {
                value = if ((value and 1) != 0) (value ushr 1) xor POLY else value ushr 1
            }
            value
        }
    }

    private var crc: Int = -1

    actual override val value: Int get() = crc.inv()

    @OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
    private fun updateSlice(data: ByteArray, start: Int, end: Int) {
        val length = end - start
        if (length <= 0) return

        if (length < NATIVE_THRESHOLD) {
            var result = crc
            var index = start
            while (index < end) {
                result = TABLE[(result xor data[index++].toInt()) and 0xFF] xor (result ushr 8)
            }
            crc = result
            return
        }

        crc = crc32(
            crc.inv().toUInt().convert(),
            data.usePinned { pinned -> pinned.addressOf(start).reinterpret() },
            length.toUInt().convert(),
        ).toInt().inv()
    }

    actual fun update(v: Byte): CRC32 {
        crc = TABLE[(crc xor v.toInt()) and 0xFF] xor (crc ushr 8)
        return this
    }

    actual fun update(v1: Byte, v2: Byte): CRC32 {
        crc = TABLE[(crc xor v1.toInt()) and 0xFF] xor (crc ushr 8)
        crc = TABLE[(crc xor v2.toInt()) and 0xFF] xor (crc ushr 8)
        return this
    }

    actual fun update(v1: Byte, v2: Byte, v3: Byte): CRC32 {
        crc = TABLE[(crc xor v1.toInt()) and 0xFF] xor (crc ushr 8)
        crc = TABLE[(crc xor v2.toInt()) and 0xFF] xor (crc ushr 8)
        crc = TABLE[(crc xor v3.toInt()) and 0xFF] xor (crc ushr 8)
        return this
    }

    actual fun update(vararg arr: Byte): CRC32 {
        updateSlice(arr, 0, arr.size)
        return this
    }

    actual override fun update(data: ByteArray, start: Int, end: Int): CRC32 {
        if (start !in 0 .. end || end > data.size) throw IndexOutOfBoundsException("Invalid range [$start, $end) for array of size ${data.size}")
        updateSlice(data, start, end)
        return this
    }

    actual override fun reset(): Int {
        val result = crc.inv()
        crc = -1
        return result
    }
}
