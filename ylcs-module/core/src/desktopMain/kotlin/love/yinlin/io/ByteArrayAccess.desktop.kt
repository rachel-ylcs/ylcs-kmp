package love.yinlin.io

import java.lang.invoke.MethodHandles
import java.nio.ByteOrder

@PublishedApi
internal actual class ByteArrayAccess actual constructor(private val bytes: ByteArray) {
    companion object {
        private val bigShort = MethodHandles.byteArrayViewVarHandle(ShortArray::class.java, ByteOrder.BIG_ENDIAN)
        private val littleShort = MethodHandles.byteArrayViewVarHandle(ShortArray::class.java, ByteOrder.LITTLE_ENDIAN)
        private val bigInt = MethodHandles.byteArrayViewVarHandle(IntArray::class.java, ByteOrder.BIG_ENDIAN)
        private val littleInt = MethodHandles.byteArrayViewVarHandle(IntArray::class.java, ByteOrder.LITTLE_ENDIAN)
        private val bigLong = MethodHandles.byteArrayViewVarHandle(LongArray::class.java, ByteOrder.BIG_ENDIAN)
        private val littleLong = MethodHandles.byteArrayViewVarHandle(LongArray::class.java, ByteOrder.LITTLE_ENDIAN)
    }

    actual fun readShort(index: Int, endian: Endian): Short = if (endian === Endian.BIG) bigShort.get(bytes, index) as Short else littleShort.get(bytes, index) as Short

    actual fun readInt(index: Int, endian: Endian): Int = if (endian === Endian.BIG) bigInt.get(bytes, index) as Int else littleInt.get(bytes, index) as Int

    actual fun readLong(index: Int, endian: Endian): Long = if (endian === Endian.BIG) bigLong.get(bytes, index) as Long else littleLong.get(bytes, index) as Long

    actual fun writeShort(index: Int, value: Short, endian: Endian) {
        if (endian === Endian.BIG) bigShort.set(bytes, index, value)
        else littleShort.set(bytes, index, value)
    }

    actual fun writeInt(index: Int, value: Int, endian: Endian) {
        if (endian === Endian.BIG) bigInt.set(bytes, index, value)
        else littleInt.set(bytes, index, value)
    }

    actual fun writeLong(index: Int, value: Long, endian: Endian) {
        if (endian === Endian.BIG) bigLong.set(bytes, index, value)
        else littleLong.set(bytes, index, value)
    }
}
