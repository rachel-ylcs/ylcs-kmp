package love.yinlin.foundation.compression

internal abstract class CompressionStreamInput {
    abstract val position: Int
    abstract suspend fun readOrEnd(): Int
    abstract suspend fun consume(block: (ByteArray, Int, Int) -> Int): Boolean

    suspend fun readByte(): Int {
        val value = readOrEnd()
        if (value < 0) throw CompressionTruncatedInputException("Truncated compressed data", position)
        return value
    }

    suspend fun readShortLE(): Int {
        val low = readByte()
        return low or (readByte() shl 8)
    }

    suspend fun readInt(littleEndian: Boolean): Int {
        var value = 0
        for (index in 0 ..< 4) {
            val shift = if (littleEndian) index * 8 else (3 - index) * 8
            value = value or (readByte() shl shift)
        }
        return value
    }

    open suspend fun copyTo(output: CompressionDecodeOutput, count: Int) {
        repeat(count) { output.writeByte(readByte()) }
    }
}
