package love.yinlin.io

import org.khronos.webgl.DataView
import org.khronos.webgl.Int8Array

@PublishedApi
internal actual class ByteArrayAccess actual constructor(private val bytes: ByteArray) {
    val view = bytes.unsafeCast<Int8Array>().let { DataView(it.buffer, it.byteOffset, it.byteLength) }

    actual fun readShort(index: Int, endian: Endian): Short {
        ByteArrayScalarAccess.checkIntegerRange(view.byteLength, index, Short.SIZE_BYTES)
        return view.getInt16(index, endian === Endian.LITTLE)
    }

    actual fun readInt(index: Int, endian: Endian): Int {
        ByteArrayScalarAccess.checkIntegerRange(view.byteLength, index, Int.SIZE_BYTES)
        return view.getInt32(index, endian === Endian.LITTLE)
    }

    actual fun readLong(index: Int, endian: Endian): Long {
        ByteArrayScalarAccess.checkIntegerRange(view.byteLength, index, Long.SIZE_BYTES)
        val little = endian === Endian.LITTLE
        val first = view.getInt32(index, little)
        val second = view.getInt32(index + Int.SIZE_BYTES, little)
        val high = if (little) second else first
        val low = if (little) first else second
        return (high.toLong() shl 32) or (low.toLong() and 0xFFFFFFFFL)
    }

    actual fun writeShort(index: Int, value: Short, endian: Endian) = with(ByteArrayScalarAccess) { bytes.writeShortScalar(index, value, endian) }

    actual fun writeInt(index: Int, value: Int, endian: Endian) = with(ByteArrayScalarAccess) { bytes.writeIntScalar(index, value, endian) }

    actual fun writeLong(index: Int, value: Long, endian: Endian) = with(ByteArrayScalarAccess) { bytes.writeLongScalar(index, value, endian) }
}
