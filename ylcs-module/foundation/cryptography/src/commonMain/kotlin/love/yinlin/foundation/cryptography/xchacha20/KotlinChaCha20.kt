package love.yinlin.foundation.cryptography.xchacha20

import love.yinlin.exception.cleaning
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

internal class KotlinChaCha20(key: ByteArray, nonce: ByteArray) : ChaCha20Transform {
    private val initial = initialState(key)
    private val block = IntArray(16)
    private var counter = 0L
    private var blockOffset = 64

    init {
        val nonceIO = ByteArrayIO(nonce)
        for (index in 0 ..< 3) {
            initial[13 + index] = nonceIO.readInt(index * 4, Endian.LITTLE)
        }
    }

    override fun apply(input: ByteArray, start: Int, count: Int, output: ByteArray, offset: Int) {
        val inputIO = ByteArrayIO(input)
        val outputIO = ByteArrayIO(output)
        var cursor = 0

        while (cursor < count) {
            if (blockOffset == 64) generateBlock()
            val end = cursor + minOf(count - cursor, 64 - blockOffset)

            while (cursor < end) {
                val word = block[blockOffset ushr 2]
                if (blockOffset and 3 == 0 && end - cursor >= 4) {
                    outputIO.writeInt(offset + cursor, inputIO.readInt(start + cursor, Endian.LITTLE) xor word, Endian.LITTLE)
                    blockOffset += 4
                    cursor += 4
                }
                else {
                    output[offset + cursor] = (input[start + cursor].toInt() xor (word ushr ((blockOffset and 3) * 8))).toByte()
                    blockOffset++
                    cursor++
                }
            }
        }
    }

    private fun generateBlock() {
        require(counter <= UInt.MAX_VALUE.toLong()) { "ChaCha20 counter overflow" }

        initial[12] = counter.toInt()
        initial.copyInto(block)
        permute(block)

        for (index in block.indices) {
            block[index] += initial[index]
        }

        counter++
        blockOffset = 0
    }

    override fun close() {
        initial.fill(0)
        block.fill(0)
    }

    companion {
        private val constants: IntArray = [0x61707865, 0x3320646e, 0x79622d32, 0x6b206574]
        private val derivedWords: IntArray = [0, 1, 2, 3, 12, 13, 14, 15]

        fun deriveKey(key: ByteArray, nonce: ByteArray): ByteArray {
            val state = initialState(key)

            cleaning({
                val nonceIO = ByteArrayIO(nonce)
                for (index in 0 ..< 4) state[12 + index] = nonceIO.readInt(index * 4, Endian.LITTLE)
                permute(state)
                val output = ByteArrayIO(32)
                for (index in derivedWords.indices) output.writeInt(index * 4, state[derivedWords[index]], Endian.LITTLE)
                return output.bytes
            }) {
                state.fill(0)
            }
        }

        private fun initialState(key: ByteArray): IntArray {
            val state = IntArray(16)
            constants.copyInto(state)
            val keyIO = ByteArrayIO(key)

            for (index in 0 ..< 8) {
                state[4 + index] = keyIO.readInt(index * 4, Endian.LITTLE)
            }

            return state
        }

        @Suppress("NOTHING_TO_INLINE")
        private inline fun quarter(state: IntArray, a: Int, b: Int, c: Int, d: Int) {
            val firstA = state[a] + state[b]
            val firstD = (state[d] xor firstA).rotateLeft(16)
            val firstC = state[c] + firstD
            val firstB = (state[b] xor firstC).rotateLeft(12)
            val nextA = firstA + firstB
            val nextD = (firstD xor nextA).rotateLeft(8)
            val nextC = firstC + nextD
            val nextB = (firstB xor nextC).rotateLeft(7)

            state[a] = nextA
            state[b] = nextB
            state[c] = nextC
            state[d] = nextD
        }

        private fun permute(state: IntArray) {
            repeat(10) {
                quarter(state, 0, 4, 8, 12)
                quarter(state, 1, 5, 9, 13)
                quarter(state, 2, 6, 10, 14)
                quarter(state, 3, 7, 11, 15)
                quarter(state, 0, 5, 10, 15)
                quarter(state, 1, 6, 11, 12)
                quarter(state, 2, 7, 8, 13)
                quarter(state, 3, 4, 9, 14)
            }
        }
    }
}
