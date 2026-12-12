package love.yinlin.io

@PublishedApi
internal expect class ByteArrayAccess(bytes: ByteArray) {
    fun readShort(index: Int, endian: Endian): Short
    fun readInt(index: Int, endian: Endian): Int
    fun readLong(index: Int, endian: Endian): Long
    fun writeShort(index: Int, value: Short, endian: Endian)
    fun writeInt(index: Int, value: Int, endian: Endian)
    fun writeLong(index: Int, value: Long, endian: Endian)
}
