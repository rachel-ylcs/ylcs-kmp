package love.yinlin.io

@PublishedApi
@Suppress("NOTHING_TO_INLINE")
internal class ByteArrayScalarAccess(@PublishedApi internal val bytes: ByteArray) {
    @PublishedApi
    internal companion object {
        inline fun checkIntegerRange(size: Int, index: Int, width: Int) {
            if (index < 0 || index > size - width) throwIntegerRange(size, index, width)
        }

        fun throwIntegerRange(size: Int, index: Int, width: Int): Nothing = throw IndexOutOfBoundsException("index=$index, length=$width, size=$size")

        inline fun ByteArray.readShortScalar(index: Int, endian: Endian): Short {
            val b0 = this[index].toInt() and 0xFF
            val b1 = this[index + 1].toInt() and 0xFF
            val value = if (endian === Endian.BIG) (b0 shl 8) or b1 else (b1 shl 8) or b0
            return value.toShort()
        }

        inline fun ByteArray.readIntScalar(index: Int, endian: Endian): Int {
            val b0 = this[index].toInt() and 0xFF
            val b3 = this[index + 3].toInt() and 0xFF
            val b1 = this[index + 1].toInt() and 0xFF
            val b2 = this[index + 2].toInt() and 0xFF
            return if (endian === Endian.BIG) (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3 else (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        }

        inline fun ByteArray.readLongScalar(index: Int, endian: Endian): Long {
            val b0 = this[index].toLong() and 0xFFL
            val b7 = this[index + 7].toLong() and 0xFFL
            val b1 = this[index + 1].toLong() and 0xFFL
            val b2 = this[index + 2].toLong() and 0xFFL
            val b3 = this[index + 3].toLong() and 0xFFL
            val b4 = this[index + 4].toLong() and 0xFFL
            val b5 = this[index + 5].toLong() and 0xFFL
            val b6 = this[index + 6].toLong() and 0xFFL
            return if (endian === Endian.BIG) (b0 shl 56) or (b1 shl 48) or (b2 shl 40) or (b3 shl 32) or (b4 shl 24) or (b5 shl 16) or (b6 shl 8) or b7 else (b7 shl 56) or (b6 shl 48) or (b5 shl 40) or (b4 shl 32) or (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        }

        fun ByteArray.writeShortScalar(index: Int, value: Short, endian: Endian) {
            checkIntegerRange(size, index, Short.SIZE_BYTES)
            val bits = value.toInt()
            if (endian === Endian.BIG) {
                this[index] = (bits ushr 8).toByte()
                this[index + 1] = bits.toByte()
            }
            else {
                this[index] = bits.toByte()
                this[index + 1] = (bits ushr 8).toByte()
            }
        }

        fun ByteArray.writeIntScalar(index: Int, value: Int, endian: Endian) {
            checkIntegerRange(size, index, Int.SIZE_BYTES)
            if (endian === Endian.BIG) {
                this[index] = (value ushr 24).toByte()
                this[index + 1] = (value ushr 16).toByte()
                this[index + 2] = (value ushr 8).toByte()
                this[index + 3] = value.toByte()
            }
            else {
                this[index] = value.toByte()
                this[index + 1] = (value ushr 8).toByte()
                this[index + 2] = (value ushr 16).toByte()
                this[index + 3] = (value ushr 24).toByte()
            }
        }

        fun ByteArray.writeLongScalar(index: Int, value: Long, endian: Endian) {
            checkIntegerRange(size, index, Long.SIZE_BYTES)
            if (endian === Endian.BIG) {
                this[index] = (value ushr 56).toByte()
                this[index + 1] = (value ushr 48).toByte()
                this[index + 2] = (value ushr 40).toByte()
                this[index + 3] = (value ushr 32).toByte()
                this[index + 4] = (value ushr 24).toByte()
                this[index + 5] = (value ushr 16).toByte()
                this[index + 6] = (value ushr 8).toByte()
                this[index + 7] = value.toByte()
            }
            else {
                this[index] = value.toByte()
                this[index + 1] = (value ushr 8).toByte()
                this[index + 2] = (value ushr 16).toByte()
                this[index + 3] = (value ushr 24).toByte()
                this[index + 4] = (value ushr 32).toByte()
                this[index + 5] = (value ushr 40).toByte()
                this[index + 6] = (value ushr 48).toByte()
                this[index + 7] = (value ushr 56).toByte()
            }
        }
    }

    inline fun readShort(index: Int, endian: Endian): Short = bytes.readShortScalar(index, endian)
    inline fun readInt(index: Int, endian: Endian): Int = bytes.readIntScalar(index, endian)
    inline fun readLong(index: Int, endian: Endian): Long = bytes.readLongScalar(index, endian)
    inline fun writeShort(index: Int, value: Short, endian: Endian) = bytes.writeShortScalar(index, value, endian)
    inline fun writeInt(index: Int, value: Int, endian: Endian) = bytes.writeIntScalar(index, value, endian)
    inline fun writeLong(index: Int, value: Long, endian: Endian) = bytes.writeLongScalar(index, value, endian)
}
