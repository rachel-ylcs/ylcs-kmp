package love.yinlin.foundation.cryptography

/**
 * 标准 xxHash64（XXH64，seed = 0），非密码学高速散列，用于 Zstandard 帧内容校验等场景。
 */
object XXHash64 {
    private const val P1 = -7046029288634856825L
    private const val P2 = -4417276706812531889L
    private const val P3 = 1609587929392839161L
    private const val P4 = -8796714831421723037L
    private const val P5 = 2870177450012600261L

    private fun rotateLeft(value: Long, bits: Int): Long = (value shl bits) or (value ushr (64 - bits))

    private fun round(accumulator: Long, input: Long): Long {
        var result = accumulator + input * P2
        result = rotateLeft(result, 31)
        return result * P1
    }

    private fun mergeRound(accumulator: Long, value: Long): Long {
        val mixed = round(0L, value)
        return (accumulator xor mixed) * P1 + P4
    }

    private fun readLongLE(data: ByteArray, offset: Int): Long {
        var result = 0L
        for (index in 0 ..< 8) result = result or ((data[offset + index].toLong() and 0xFF) shl (index * 8))
        return result
    }

    private fun readIntLE(data: ByteArray, offset: Int): Long {
        var result = 0L
        for (index in 0 ..< 4) result = result or ((data[offset + index].toLong() and 0xFF) shl (index * 8))
        return result
    }

    fun hash(data: ByteArray, start: Int = 0, end: Int = data.size): Long {
        if (start !in 0 .. end || end > data.size) {
            throw IndexOutOfBoundsException("Invalid range [$start, $end) for array of size ${data.size}")
        }
        val length = end - start
        var position = start
        var hash: Long
        if (length >= 32) {
            var v1 = P1 + P2
            var v2 = P2
            var v3 = 0L
            var v4 = -P1
            val limit = end - 32
            while (position <= limit) {
                v1 = round(v1, readLongLE(data, position))
                v2 = round(v2, readLongLE(data, position + 8))
                v3 = round(v3, readLongLE(data, position + 16))
                v4 = round(v4, readLongLE(data, position + 24))
                position += 32
            }
            hash = rotateLeft(v1, 1) + rotateLeft(v2, 7) + rotateLeft(v3, 12) + rotateLeft(v4, 18)
            hash = mergeRound(hash, v1)
            hash = mergeRound(hash, v2)
            hash = mergeRound(hash, v3)
            hash = mergeRound(hash, v4)
        }
        else hash = P5
        hash += length.toLong()
        while (position + 8 <= end) {
            val value = round(0L, readLongLE(data, position))
            hash = hash xor value
            hash = rotateLeft(hash, 27) * P1 + P4
            position += 8
        }
        if (position + 4 <= end) {
            hash = hash xor (readIntLE(data, position) * P1)
            hash = rotateLeft(hash, 23) * P2 + P3
            position += 4
        }
        while (position < end) {
            hash = hash xor ((data[position++].toLong() and 0xFF) * P5)
            hash = rotateLeft(hash, 11) * P1
        }
        hash = hash xor (hash ushr 33)
        hash *= P2
        hash = hash xor (hash ushr 29)
        hash *= P3
        hash = hash xor (hash ushr 32)
        return hash
    }
}
