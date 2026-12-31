package love.yinlin.foundation.digest.xxhash64

import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.foundation.digest.IntegerDigest
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.io.IncrementalSession

/**
 * 标准 xxHash64（XXH64，seed = 0），非密码学高速散列
 */
object XXHash64 : IntegerDigest<Long>(), IncrementalDigest<ByteArray, Long> {
    private class Session : DigestSession<ByteArray, Long>() {
        companion {
            private const val P1 = -7046029288634856825L
            private const val P2 = -4417276706812531889L
            private const val P3 = 1609587929392839161L
            private const val P4 = -8796714831421723037L
            private const val P5 = 2870177450012600261L

            @Suppress("NOTHING_TO_INLINE")
            private inline fun round(accumulator: Long, input: Long): Long = (accumulator + input * P2).rotateLeft(31) * P1
        }

        private val buffer = ByteArray(32)
        private val bufferIO = ByteArrayIO(buffer)
        private var buffered = 0
        private var totalLength = 0L
        private var v1 = P1 + P2
        private var v2 = P2
        private var v3 = 0L
        private var v4 = -P1

        @Suppress("NOTHING_TO_INLINE")
        private inline fun processBlock(input: ByteArrayIO, offset: Int) {
            v1 = round(v1, input.readLong(offset, Endian.LITTLE))
            v2 = round(v2, input.readLong(offset + 8, Endian.LITTLE))
            v3 = round(v3, input.readLong(offset + 16, Endian.LITTLE))
            v4 = round(v4, input.readLong(offset + 24, Endian.LITTLE))
        }

        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            totalLength += end - start
            var cursor = start

            if (buffered > 0) {
                val count = minOf(buffer.size - buffered, end - cursor)
                data.copyInto(buffer, buffered, cursor, cursor + count)
                buffered += count
                cursor += count
                if (buffered == buffer.size) {
                    processBlock(bufferIO, 0)
                    buffered = 0
                }
            }

            if (cursor + 32 <= end) {
                val input = ByteArrayIO(data)
                val limit = end - 32
                while (cursor <= limit) {
                    processBlock(input, cursor)
                    cursor += 32
                }
            }

            if (cursor < end) {
                val count = end - cursor
                data.copyInto(buffer, 0, cursor, end)
                buffered = count
            }
        }

        override fun result(): Long {
            var hash = if (totalLength >= 32) {
                var laneHash = v1.rotateLeft(1) + v2.rotateLeft(7) + v3.rotateLeft(12) + v4.rotateLeft(18)
                laneHash = (laneHash xor round(0L, v1)) * P1 + P4
                laneHash = (laneHash xor round(0L, v2)) * P1 + P4
                laneHash = (laneHash xor round(0L, v3)) * P1 + P4
                laneHash = (laneHash xor round(0L, v4)) * P1 + P4
                laneHash
            }
            else P5
            hash += totalLength

            var position = 0
            while (position + 8 <= buffered) {
                val value = round(0L, bufferIO.readLong(position, Endian.LITTLE))
                hash = hash xor value
                hash = hash.rotateLeft(27) * P1 + P4
                position += 8
            }
            if (position + 4 <= buffered) {
                hash = hash xor (bufferIO.readUInt(position, Endian.LITTLE).toLong() * P1)
                hash = hash.rotateLeft(23) * P2 + P3
                position += 4
            }
            while (position < buffered) {
                hash = hash xor (bufferIO.readUByte(position++).toLong() * P5)
                hash = hash.rotateLeft(11) * P1
            }

            hash = hash xor (hash ushr 33)
            hash *= P2
            hash = hash xor (hash ushr 29)
            hash *= P3
            hash = hash xor (hash ushr 32)
            return hash
        }

        override fun clear() {
            buffer.fill(0)
            buffered = 0
            totalLength = 0
            v1 = 0
            v2 = 0
            v3 = 0
            v4 = 0
        }
    }

    override fun hash(data: ByteArray): Long = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }

    override fun newDigest(): IncrementalSession<ByteArray, Long> = Session()
}
