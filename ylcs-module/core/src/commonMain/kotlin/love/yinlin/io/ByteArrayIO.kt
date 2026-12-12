@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.io

import love.yinlin.encoding.Encoding
import love.yinlin.encoding.convert
import love.yinlin.encoding.convertStringToUTF8
import love.yinlin.extension.enum

/**
 * 读写共享的字节数组，负长度抛出 [IllegalArgumentException]，范围越界抛出 [IndexOutOfBoundsException]。
 * 每个值的写入会先校验完整范围，越界时不会部分修改 [bytes]。
 */
class ByteArrayIO(val bytes: ByteArray) {
    constructor(size: Int) : this(ByteArray(size))

    @PublishedApi
    internal val integerAccess = ByteArrayAccess(bytes)

    val size: Int get() = bytes.size

    @PublishedApi
    internal inline fun checkRange(index: Int, length: Int) {
        require(length >= 0) { "length must be non-negative: $length" }
        if (index !in 0 .. size || length > size - index) {
            throw IndexOutOfBoundsException("index=$index, length=$length, size=$size")
        }
    }

    inline fun readByte(index: Int): Byte {
        checkRange(index, Byte.SIZE_BYTES)
        return bytes[index]
    }

    inline fun readUByte(index: Int): UByte = readByte(index).toUByte()

    inline fun readBoolean(index: Int): Boolean = readByte(index).toInt() != 0

    inline fun readShort(index: Int, endian: Endian = Endian.BIG): Short = integerAccess.readShort(index, endian)

    inline fun readUShort(index: Int, endian: Endian = Endian.BIG): UShort = readShort(index, endian).toUShort()

    inline fun readChar(index: Int, endian: Endian = Endian.BIG): Char = readUShort(index, endian).toInt().toChar()

    inline fun readInt(index: Int, endian: Endian = Endian.BIG): Int = integerAccess.readInt(index, endian)

    inline fun readUInt(index: Int, endian: Endian = Endian.BIG): UInt = readInt(index, endian).toUInt()

    inline fun <reified E : Enum<E>> readEnum(index: Int, endian: Endian = Endian.BIG): E = enum(readInt(index, endian))

    inline fun readLong(index: Int, endian: Endian = Endian.BIG): Long = integerAccess.readLong(index, endian)

    inline fun readULong(index: Int, endian: Endian = Endian.BIG): ULong = readLong(index, endian).toULong()

    inline fun readFloat(index: Int): Float = Float.fromBits(readInt(index))

    inline fun readDouble(index: Int): Double = Double.fromBits(readLong(index))

    fun readString(index: Int, length: Int): String {
        checkRange(index, length)
        return bytes.decodeToString(startIndex = index, endIndex = index + length)
    }

    fun readByteArray(index: Int, length: Int): ByteArray {
        checkRange(index, length)
        return bytes.copyOfRange(index, index + length)
    }

    inline fun writeByte(index: Int, value: Byte) {
        checkRange(index, Byte.SIZE_BYTES)
        bytes[index] = value
    }

    inline fun writeUByte(index: Int, value: UByte) = writeByte(index, value.toByte())

    inline fun writeBoolean(index: Int, value: Boolean) = writeByte(index, (if (value) 1 else 0).toByte())

    inline fun writeShort(index: Int, value: Short, endian: Endian = Endian.BIG) = integerAccess.writeShort(index, value, endian)

    inline fun writeUShort(index: Int, value: UShort, endian: Endian = Endian.BIG) = writeShort(index, value.toShort(), endian)

    inline fun writeChar(index: Int, value: Char, endian: Endian = Endian.BIG) = writeShort(index, value.code.toShort(), endian)

    inline fun writeInt(index: Int, value: Int, endian: Endian = Endian.BIG) = integerAccess.writeInt(index, value, endian)

    inline fun writeUInt(index: Int, value: UInt, endian: Endian = Endian.BIG) = writeInt(index, value.toInt(), endian)

    inline fun <reified E : Enum<E>> writeEnum(index: Int, value: E, endian: Endian = Endian.BIG) = writeInt(index, value.ordinal, endian)

    inline fun writeLong(index: Int, value: Long, endian: Endian = Endian.BIG) = integerAccess.writeLong(index, value, endian)

    inline fun writeULong(index: Int, value: ULong, endian: Endian = Endian.BIG) = writeLong(index, value.toLong(), endian)

    inline fun writeFloat(index: Int, value: Float) = writeInt(index, value.toRawBits())

    inline fun writeDouble(index: Int, value: Double) = writeLong(index, value.toRawBits())

    fun writeString(index: Int, value: String, encoding: Encoding = Encoding.Default) {
        val encoded = if (encoding === Encoding.UTF8) convertStringToUTF8(value) else value.convert(encoding)
        writeByteArray(index, encoded)
    }

    fun writeByteArray(index: Int, value: ByteArray, start: Int = 0, end: Int = value.size) {
        checkRange(index, end - start)
        value.copyInto(bytes, index, start, end)
    }

    inline fun write(block: ByteArrayIO.() -> Unit): ByteArray {
        block()
        return bytes
    }
}
