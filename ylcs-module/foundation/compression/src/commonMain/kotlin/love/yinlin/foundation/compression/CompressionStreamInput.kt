package love.yinlin.foundation.compression

import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal abstract class CompressionStreamInput {
    private val fixedWidth = ByteArrayIO(Int.SIZE_BYTES)

    abstract val position: Int
    abstract suspend fun readOrEnd(): Int
    abstract suspend fun consume(block: (ByteArray, Int, Int) -> Int): Boolean
    abstract suspend fun copyTo(output: CompressionDecodeOutput, count: Int)

    suspend fun readByte(): Int {
        val value = readOrEnd()
        if (value < 0) throw CompressionException.TruncatedInput("Truncated compressed data", position)
        return value
    }

    suspend fun readShortLE(): Int {
        readFixedWidth(Short.SIZE_BYTES)
        return fixedWidth.readUShort(0, Endian.LITTLE).toInt()
    }

    suspend fun readInt(endian: Endian): Int {
        readFixedWidth(Int.SIZE_BYTES)
        return fixedWidth.readInt(0, endian)
    }

    private suspend fun readFixedWidth(size: Int) {
        for (index in 0 ..< size) {
            fixedWidth.bytes[index] = readByte().toByte()
        }
    }
}
