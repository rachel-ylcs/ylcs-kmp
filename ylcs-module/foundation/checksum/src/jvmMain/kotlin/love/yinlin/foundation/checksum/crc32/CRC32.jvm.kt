package love.yinlin.foundation.checksum.crc32

import love.yinlin.foundation.checksum.Checksum

actual class CRC32 : Checksum<Int>() {
    private val engine = java.util.zip.CRC32()

    actual override val value: Int get() = engine.value.toInt()

    actual fun update(v: Byte): CRC32 {
        engine.update(v.toInt())
        return this
    }

    actual fun update(v1: Byte, v2: Byte): CRC32 {
        engine.update(v1.toInt())
        engine.update(v2.toInt())
        return this
    }

    actual fun update(v1: Byte, v2: Byte, v3: Byte): CRC32 {
        engine.update(v1.toInt())
        engine.update(v2.toInt())
        engine.update(v3.toInt())
        return this
    }

    actual fun update(vararg arr: Byte): CRC32 {
        for (v in arr) engine.update(v.toInt())
        return this
    }

    actual override fun update(data: ByteArray, start: Int, end: Int): CRC32 {
        engine.update(data, start, end - start)
        return this
    }

    actual override fun reset(): Int {
        val result = engine.value.toInt()
        engine.reset()
        return result
    }
}
