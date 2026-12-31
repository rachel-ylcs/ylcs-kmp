package love.yinlin.foundation.cryptography.rc4

import kotlinx.io.Sink
import love.yinlin.encoding.convert
import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.CipherSession
import love.yinlin.foundation.cryptography.IncrementalCipher
import love.yinlin.io.IncrementalSession

class RC4(private val key: ByteArray) : Cipher(), IncrementalCipher {
    constructor(key: String) : this(key.convert())

    init {
        require(key.isNotEmpty()) { "RC4 key cannot be empty." }
    }

    // KSA
    private val initialState: IntArray = run {
        val state = IntArray(256)

        var i = 0
        while (i < 256) {
            state[i] = i
            i++
        }

        var j = 0
        var keyIndex = 0
        val keySize = key.size

        i = 0
        while (i < 256) {
            j = (j + state[i] + key[keyIndex].toUByte().toInt()) and 0xFF

            val temp = state[i]
            state[i] = state[j]
            state[j] = temp

            i++
            keyIndex++

            if (keyIndex == keySize) keyIndex = 0
        }

        state
    }

    private class State(private val permutation: IntArray) {
        private var i = 0
        private var j = 0

        fun transform(data: ByteArray, start: Int, end: Int, output: ByteArray) {
            for (index in start ..< end) {
                i = (i + 1) and 0xFF
                val si = permutation[i]
                j = (j + si) and 0xFF
                val sj = permutation[j]

                permutation[i] = sj
                permutation[j] = si

                val keyByte = permutation[(si + sj) and 0xFF]
                output[index - start] = (data[index].toInt() xor keyByte).toByte()
            }
        }

        fun clear() = permutation.fill(0)
    }

    private class Session(output: Sink, private val state: State) : CipherSession(output) {
        private val buffer = ByteArray(8192)

        override fun transform(data: ByteArray, start: Int, end: Int) {
            var cursor = start
            while (cursor < end) {
                val count = minOf(buffer.size, end - cursor)
                state.transform(data, cursor, cursor + count, buffer)
                output.write(buffer, 0, count)
                cursor += count
            }
        }

        override fun clear() {
            state.clear()
            buffer.fill(0)
        }
    }

    private fun run(data: ByteArray): ByteArray {
        val output = ByteArray(data.size)
        val state = State(initialState.copyOf())
        state.transform(data, 0, data.size, output)
        state.clear()
        return output
    }

    override fun newEncryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, State(initialState.copyOf()))

    override fun newDecryptor(output: Sink): IncrementalSession<ByteArray, Unit> = newEncryptor(output)

    override fun encode(data: ByteArray): ByteArray = run(data)

    override fun decode(data: ByteArray): ByteArray = run(data)
}
