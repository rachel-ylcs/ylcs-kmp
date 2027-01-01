package love.yinlin.foundation.checksum.adler32

import kotlinx.cinterop.*
import love.yinlin.foundation.checksum.Checksum
import platform.zlib.adler32

actual class Adler32 : Checksum<Int>() {
    companion {
        private const val MODULUS: Int = 65521

        private const val NATIVE_THRESHOLD: Int = 32
    }

    private var adler: Int = 1

    actual override val value: Int get() = adler

    @Suppress("NOTHING_TO_INLINE")
    private inline fun accumulate(v: Byte) {
        var a = (adler and 0xffff) + v.toUByte().toInt()
        if (a >= MODULUS) a -= MODULUS
        var b = (adler ushr 16) + a
        if (b >= MODULUS) b -= MODULUS
        adler = (b shl 16) or a
    }

    @OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
    private fun updateSlice(data: ByteArray, start: Int, end: Int) {
        val length = end - start
        if (length <= 0) return

        if (length < NATIVE_THRESHOLD) {
            var a = adler and 0xffff
            var b = adler ushr 16
            var index = start
            while (index < end) {
                a += data[index++].toUByte().toInt()
                if (a >= MODULUS) a -= MODULUS
                b += a
                if (b >= MODULUS) b -= MODULUS
            }
            adler = (b shl 16) or a
            return
        }

        adler = data.usePinned { pinned ->
            adler32(
                adler.toUInt().convert(),
                pinned.addressOf(start).reinterpret(),
                length.toUInt().convert(),
            ).toInt()
        }
    }

    actual fun update(v: Byte): Adler32 {
        accumulate(v)
        return this
    }

    actual fun update(v1: Byte, v2: Byte): Adler32 {
        accumulate(v1)
        accumulate(v2)
        return this
    }

    actual fun update(v1: Byte, v2: Byte, v3: Byte): Adler32 {
        accumulate(v1)
        accumulate(v2)
        accumulate(v3)
        return this
    }

    actual fun update(vararg arr: Byte): Adler32 {
        updateSlice(arr, 0, arr.size)
        return this
    }

    actual override fun update(data: ByteArray, start: Int, end: Int): Adler32 {
        if (start !in 0 .. end || end > data.size) throw IndexOutOfBoundsException("Invalid range [$start, $end) for array of size ${data.size}")
        updateSlice(data, start, end)
        return this
    }

    actual override fun reset(): Int {
        val result = adler
        adler = 1
        return result
    }
}
