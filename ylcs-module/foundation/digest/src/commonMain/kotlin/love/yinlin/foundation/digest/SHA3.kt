package love.yinlin.foundation.digest

import love.yinlin.io.IncrementalSession
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

class SHA3(private val type: BitType = BitType.B256) : ByteDigest(), IncrementalDigest<ByteArray, ByteArray> {
    enum class BitType(val bits: Int) {
        B224(224),
        B256(256),
        B384(384),
        B512(512)
    }

    companion {
        private val Rotations: IntArray = [0, 1, 62, 28, 27, 36, 44, 6, 55, 20, 3, 10, 43, 25, 39, 41, 45, 15, 21, 8, 18, 2, 61, 56, 14]

        private val Destinations: IntArray = IntArray(25) { source ->
            val x = source % 5
            val y = source / 5
            y + 5 * ((2 * x + 3 * y) % 5)
        }

        private val Rounds: LongArray = [
            0x0000000000000001uL.toLong(), 0x0000000000008082uL.toLong(),
            0x800000000000808auL.toLong(), 0x8000000080008000uL.toLong(),
            0x000000000000808buL.toLong(), 0x0000000080000001uL.toLong(),
            0x8000000080008081uL.toLong(), 0x8000000000008009uL.toLong(),
            0x000000000000008auL.toLong(), 0x0000000000000088uL.toLong(),
            0x0000000080008009uL.toLong(), 0x000000008000000auL.toLong(),
            0x000000008000808buL.toLong(), 0x800000000000008buL.toLong(),
            0x8000000000008089uL.toLong(), 0x8000000000008003uL.toLong(),
            0x8000000000008002uL.toLong(), 0x8000000000000080uL.toLong(),
            0x000000000000800auL.toLong(), 0x800000008000000auL.toLong(),
            0x8000000080008081uL.toLong(), 0x8000000000008080uL.toLong(),
            0x0000000080000001uL.toLong(), 0x8000000080008008uL.toLong(),
        ]
    }

    private class Sha3Stream(private val type: BitType) : DigestSession<ByteArray, ByteArray>() {
        val rate: Int = (1600 - type.bits * 2) / 8
        val state = LongArray(25)
        val buffer: ByteArray = ByteArray(rate)
        private val bufferIO = ByteArrayIO(buffer)
        private val columns = LongArray(5)
        private val rotated = LongArray(25)
        var buffered = 0

        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            val sourceIO = ByteArrayIO(data)
            var cursor = start
            while (cursor < end) {
                if (buffered == 0 && end - cursor >= rate) {
                    absorb(sourceIO, cursor)
                    cursor += rate
                    continue
                }

                val count = minOf(rate - buffered, end - cursor)
                data.copyInto(buffer, buffered, cursor, cursor + count)
                buffered += count
                cursor += count
                if (buffered == rate) {
                    absorb(bufferIO, 0)
                    buffered = 0
                }
            }
        }

        override fun result(): ByteArray {
            buffer.fill(0, buffered, rate)
            buffer[buffered] = 0x06
            buffer[rate - 1] = (buffer[rate - 1].toInt() xor 0x80).toByte()
            absorb(bufferIO, 0)
            return ByteArray(type.bits / 8) { index -> (state[index / 8] ushr ((index % 8) * 8)).toByte() }
        }

        private fun absorb(block: ByteArrayIO, offset: Int) {
            for (index in 0 ..< rate / 8) {
                state[index] = state[index] xor block.readLong(offset + index * 8, Endian.LITTLE)
            }
            for (constant in Rounds) {
                for (x in 0 .. 4) columns[x] = state[x] xor state[x + 5] xor state[x + 10] xor state[x + 15] xor state[x + 20]
                val c0 = columns[0]
                val c1 = columns[1]
                val c2 = columns[2]
                val c3 = columns[3]
                val c4 = columns[4]
                val t0 = c4 xor c1.rotateLeft(1)
                val t1 = c0 xor c2.rotateLeft(1)
                val t2 = c1 xor c3.rotateLeft(1)
                val t3 = c2 xor c4.rotateLeft(1)
                val t4 = c3 xor c0.rotateLeft(1)
                for (y in 0 .. 4) {
                    val base = y * 5
                    state[base] = state[base] xor t0
                    state[base + 1] = state[base + 1] xor t1
                    state[base + 2] = state[base + 2] xor t2
                    state[base + 3] = state[base + 3] xor t3
                    state[base + 4] = state[base + 4] xor t4
                }

                for (index in 0 .. 24) rotated[Destinations[index]] = state[index].rotateLeft(Rotations[index])

                for (y in 0 .. 4) {
                    val base = y * 5
                    val r0 = rotated[base]
                    val r1 = rotated[base + 1]
                    val r2 = rotated[base + 2]
                    val r3 = rotated[base + 3]
                    val r4 = rotated[base + 4]
                    state[base] = r0 xor (r1.inv() and r2)
                    state[base + 1] = r1 xor (r2.inv() and r3)
                    state[base + 2] = r2 xor (r3.inv() and r4)
                    state[base + 3] = r3 xor (r4.inv() and r0)
                    state[base + 4] = r4 xor (r0.inv() and r1)
                }

                state[0] = state[0] xor constant
            }
        }

        override fun clear() {
            state.fill(0)
            buffer.fill(0)
            columns.fill(0)
            rotated.fill(0)
            buffered = 0
        }
    }

    override fun newDigest(): IncrementalSession<ByteArray, ByteArray> = Sha3Stream(type)

    override fun encode(data: ByteArray): ByteArray = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
