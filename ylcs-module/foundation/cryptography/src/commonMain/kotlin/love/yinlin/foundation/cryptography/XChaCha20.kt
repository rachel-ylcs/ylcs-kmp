package love.yinlin.foundation.cryptography

import love.yinlin.encoding.convert
import love.yinlin.exception.cleaning
import kotlinx.io.Sink
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.io.IncrementalSession

class XChaCha20(key: ByteArray) : Cipher(), IncrementalCipher {
    private val key = key.copyOf()
    constructor(key: String) : this(key.convert())

    private object ChaCha20 {
        val Constants: IntArray = [0x61707865, 0x3320646e, 0x79622d32, 0x6b206574]
        val Destinations = [0, 1, 2, 3, 12, 13, 14, 15].withIndex()

        fun quarter(state: IntArray, a: Int, b: Int, c: Int, d: Int) {
            state[a] += state[b]
            state[d] = (state[d] xor state[a]).rotateLeft(16)
            state[c] += state[d]
            state[b] = (state[b] xor state[c]).rotateLeft(12)
            state[a] += state[b]
            state[d] = (state[d] xor state[a]).rotateLeft(8)
            state[c] += state[d]
            state[b] = (state[b] xor state[c]).rotateLeft(7)
        }

        fun permute(state: IntArray) {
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

        fun hChaCha20(key: ByteArray, nonce: ByteArray): ByteArray {
            require(key.size == 32 && nonce.size == 16)
            val working = IntArray(16)
            Constants.copyInto(working)
            val keyIO = ByteArrayIO(key)
            val nonceIO = ByteArrayIO(nonce)
            for (index in 0 .. 7) working[4 + index] = keyIO.readInt(index * 4, Endian.LITTLE)
            for (index in 0 .. 3) working[12 + index] = nonceIO.readInt(index * 4, Endian.LITTLE)
            permute(working)
            return ByteArrayIO(32).write {
                for ([destination, source] in Destinations) writeInt(destination * 4, working[source], Endian.LITTLE)
                working.fill(0)
            }
        }

        private fun block(key: ByteArray, nonce: ByteArray, counter: UInt): ByteArray {
            require(key.size == 32 && nonce.size == 12)
            val initial = IntArray(16)
            Constants.copyInto(initial)
            val keyIO = ByteArrayIO(key)
            val nonceIO = ByteArrayIO(nonce)
            for (index in 0 .. 7) initial[4 + index] = keyIO.readInt(index * 4, Endian.LITTLE)
            initial[12] = counter.toInt()
            for (index in 0 .. 2) initial[13 + index] = nonceIO.readInt(index * 4, Endian.LITTLE)
            val working = initial.copyOf()
            permute(working)
            return ByteArrayIO(64).write {
                for (index in working.indices) writeInt(index * 4, working[index] + initial[index], Endian.LITTLE)
                initial.fill(0)
                working.fill(0)
            }
        }

        fun transform(key: ByteArray, nonce: ByteArray, data: ByteArray, counter: UInt = 0u, byteOffset: Int = 0, inputOffset: Int = 0, outputOffset: Int = 0, inputEnd: Int = data.size): ByteArray {
            require(key.size == 32 && nonce.size == 12)
            require(byteOffset in 0 .. 63)
            require(inputOffset in 0 .. inputEnd && inputEnd <= data.size)
            val size = inputEnd - inputOffset
            require(outputOffset >= 0 && size <= Int.MAX_VALUE - outputOffset)
            val blocks = (byteOffset.toLong() + size + 63) / 64
            require(blocks == 0L || counter.toLong() + blocks - 1 <= UInt.MAX_VALUE.toLong()) { "ChaCha20 counter overflow" }

            val output = ByteArray(size + outputOffset)
            if (size == 0) return output
            if (size <= 64 - byteOffset) {
                val block = block(key, nonce, counter)
                for (index in 0 ..< size) {
                    output[outputOffset + index] = (data[inputOffset + index].toInt() xor block[byteOffset + index].toInt()).toByte()
                }
                block.fill(0)
                return output
            }

            val initial = IntArray(16)
            Constants.copyInto(initial)
            val keyIO = ByteArrayIO(key)
            val nonceIO = ByteArrayIO(nonce)
            for (index in 0 .. 7) initial[4 + index] = keyIO.readInt(index * 4, Endian.LITTLE)
            for (index in 0 .. 2) initial[13 + index] = nonceIO.readInt(index * 4, Endian.LITTLE)
            val working = IntArray(16)
            val inputIO = ByteArrayIO(data)
            val outputIO = ByteArrayIO(output)

            return cleaning({
                var cursor = 0
                var blockCounter = counter
                var skip = byteOffset
                while (cursor < size) {
                    initial[12] = blockCounter.toInt()
                    initial.copyInto(working)
                    permute(working)
                    val count = minOf(64 - skip, size - cursor)
                    var index = 0
                    while (index < count) {
                        val blockIndex = skip + index
                        val wordIndex = blockIndex ushr 2
                        val word = working[wordIndex] + initial[wordIndex]
                        val position = cursor + index
                        val inputPosition = inputOffset + position
                        val outputPosition = outputOffset + position
                        if ((blockIndex and 3) == 0 && count - index >= 4) {
                            outputIO.writeInt(outputPosition, inputIO.readInt(inputPosition, Endian.LITTLE) xor word, Endian.LITTLE)
                            index += 4
                        }
                        else {
                            output[outputPosition] = (data[inputPosition].toInt() xor (word ushr ((blockIndex and 3) * 8))).toByte()
                            index++
                        }
                    }
                    cursor += count
                    blockCounter++
                    skip = 0
                }
                output
            }) {
                initial.fill(0)
                working.fill(0)
            }
        }
    }

    private object XChaCha20 {
        fun transform(key: ByteArray, nonce: ByteArray, data: ByteArray, counter: UInt = 0u, byteOffset: Int = 0, inputOffset: Int = 0, outputOffset: Int = 0): ByteArray {
            require(key.size == 32 && nonce.size == 24)
            val subkey = ChaCha20.hChaCha20(key, nonce.copyOfRange(0, 16))
            val shortNonce = ByteArray(12)
            nonce.copyInto(shortNonce, 4, 16, 24)
            return cleaning({
                ChaCha20.transform(subkey, shortNonce, data, counter, byteOffset, inputOffset, outputOffset)
            }) { subkey.fill(0) }
        }
    }

    init {
        require(key.size == 32) { "XChaCha20 key size must be 32 bytes." }
    }

    private inner class Session(output: Sink, private val encrypt: Boolean) : CipherSession(output) {
        private val nonce = if (encrypt) SecureEntropy.bytes(24) else ByteArray(24)
        private val shortNonce = ByteArray(12)
        private var nonceBytes = 0
        private var subkey: ByteArray? = null
        private var position = 0L

        private fun start() {
            if (subkey != null) return
            subkey = ChaCha20.hChaCha20(key, nonce.copyOfRange(0, 16))
            nonce.copyInto(shortNonce, 4, 16, 24)
            if (encrypt) output.write(nonce)
        }

        override fun transform(data: ByteArray, start: Int, end: Int) {
            var cursor = start
            if (!encrypt && nonceBytes < nonce.size) {
                val count = minOf(nonce.size - nonceBytes, end - cursor)
                data.copyInto(nonce, nonceBytes, cursor, cursor + count)
                nonceBytes += count
                cursor += count
                if (nonceBytes < nonce.size) return
            }
            start()

            val derivedKey = checkNotNull(subkey)
            while (cursor < end) {
                val count = minOf(8192, end - cursor)
                require(position + count <= (UInt.MAX_VALUE.toLong() + 1) * 64) { "ChaCha20 counter overflow" }
                val result = ChaCha20.transform(
                    derivedKey, shortNonce, data,
                    counter = (position / 64).toUInt(),
                    byteOffset = (position % 64).toInt(),
                    inputOffset = cursor,
                    inputEnd = cursor + count,
                )
                try {
                    output.write(result)
                }
                finally {
                    result.fill(0)
                }
                position += count
                cursor += count
            }
        }

        override fun complete() {
            if (encrypt) start()
            else require(nonceBytes == nonce.size) { "Truncated XChaCha20 packet." }
        }

        override fun clear() {
            subkey?.fill(0)
            subkey = null
            shortNonce.fill(0)
            nonce.fill(0)
        }
    }

    /** 沿用现有的 nonce 前缀格式。此格式没有认证标签。 */
    override fun newEncryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, encrypt = true)

    override fun newDecryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, encrypt = false)

    override fun encode(data: ByteArray): ByteArray {
        val nonce = SecureEntropy.bytes(24)
        require(data.size <= Int.MAX_VALUE - nonce.size)
        return XChaCha20.transform(key, nonce, data, outputOffset = nonce.size).also { nonce.copyInto(it) }
    }

    override fun decode(data: ByteArray): ByteArray {
        require(data.size >= 24) { "Truncated XChaCha20 packet." }
        return XChaCha20.transform(key, data.copyOfRange(0, 24), data, inputOffset = 24)
    }
}
