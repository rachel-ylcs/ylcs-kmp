@file:OptIn(ExperimentalNativeApi::class)
@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.io

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.*
import love.yinlin.bit.highInt
import love.yinlin.bit.lowInt
import love.yinlin.bit.pack

@PublishedApi
internal actual class ByteArrayAccess actual constructor(private val bytes: ByteArray) {
    // Kotlin/Native's integer array accessors use little endian and check the entire value.
    // Inline the scalar access into its caller so a hot loop can avoid a safe point prologue per value.
    companion object {
        private inline fun Short.swapBytes(): Short {
            val value = toInt() and 0xFFFF
            return ((value ushr 8) or (value shl 8)).toShort()
        }

        private inline fun Int.swapBytes(): Int = (this ushr 24) or ((this ushr 8) and 0xFF00) or ((this shl 8) and 0xFF0000) or (this shl 24)

        private inline fun Long.swapBytes(): Long = lowInt.swapBytes() pack highInt.swapBytes()
    }

    actual fun readShort(index: Int, endian: Endian): Short {
        val value = bytes.getShortAt(index)
        return if (endian === Endian.BIG) value.swapBytes() else value
    }

    actual fun readInt(index: Int, endian: Endian): Int {
        val value = bytes.getIntAt(index)
        return if (endian === Endian.BIG) value.swapBytes() else value
    }

    actual fun readLong(index: Int, endian: Endian): Long {
        val value = bytes.getLongAt(index)
        return if (endian === Endian.BIG) value.swapBytes() else value
    }

    actual fun writeShort(index: Int, value: Short, endian: Endian) {
        bytes.setShortAt(index, if (endian === Endian.BIG) value.swapBytes() else value)
    }

    actual fun writeInt(index: Int, value: Int, endian: Endian) {
        bytes.setIntAt(index, if (endian === Endian.BIG) value.swapBytes() else value)
    }

    actual fun writeLong(index: Int, value: Long, endian: Endian) {
        bytes.setLongAt(index, if (endian === Endian.BIG) value.swapBytes() else value)
    }
}
