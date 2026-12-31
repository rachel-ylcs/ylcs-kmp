package love.yinlin.foundation.cryptography.xchacha20

import kotlinx.io.Sink
import love.yinlin.encoding.convert
import love.yinlin.exception.cleaning
import love.yinlin.foundation.cryptography.Cipher
import love.yinlin.foundation.cryptography.CipherSession
import love.yinlin.foundation.cryptography.IncrementalCipher
import love.yinlin.foundation.cryptography.PlatformCryptography
import love.yinlin.foundation.cryptography.SecureEntropy
import love.yinlin.io.IncrementalSession

class XChaCha20(key: ByteArray) : Cipher(), IncrementalCipher {
    private val key = key.copyOf()
    constructor(key: String) : this(key.convert())

    private fun openTransform(nonce: ByteArray, count: Int): ChaCha20Transform {
        val shortNonce = ByteArray(12)
        nonce.copyInto(shortNonce, 4, 16, 24)
        val subkey = KotlinChaCha20.deriveKey(key, nonce)

        return cleaning({
            val platform = if (count >= 256) PlatformCryptography.chacha20Transform(subkey, shortNonce) else null
            platform ?: KotlinChaCha20(subkey, shortNonce)
        }) {
            subkey.fill(0)
            shortNonce.fill(0)
        }
    }

    private fun transform(nonce: ByteArray, data: ByteArray, inputOffset: Int, outputOffset: Int): ByteArray {
        val count = data.size - inputOffset
        val output = ByteArray(count + outputOffset)
        if (count > 0) openTransform(nonce, count).use { it.apply(data, inputOffset, count, output, outputOffset) }
        return output
    }

    init {
        require(key.size == 32) { "XChaCha20 key size must be 32 bytes." }
    }

    private inner class Session(output: Sink, private val encrypt: Boolean) : CipherSession(output) {
        private val nonce = if (encrypt) SecureEntropy.bytes(24) else ByteArray(24)
        private var nonceBytes = 0
        private var started = false
        private var engine: ChaCha20Transform? = null
        private var buffer = ByteArray(0)
        private var position = 0L

        private fun start() {
            if (started) return
            started = true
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

            if (cursor == end) return
            val target = engine ?: openTransform(nonce, end - cursor).also { engine = it }

            while (cursor < end) {
                val count = minOf(8192, end - cursor)
                require(position + count <= (UInt.MAX_VALUE.toLong() + 1) * 64) { "ChaCha20 counter overflow" }
                if (buffer.size < count) buffer = ByteArray(maxOf(count, minOf(8192, buffer.size * 2)))

                cleaning({
                    target.apply(data, cursor, count, buffer, 0)
                    output.write(buffer, 0, count)
                }) {
                    buffer.fill(0, 0, count)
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
            engine?.close()
            engine = null
            buffer.fill(0)
            nonce.fill(0)
        }
    }

    override fun newEncryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, encrypt = true)

    override fun newDecryptor(output: Sink): IncrementalSession<ByteArray, Unit> = Session(output, encrypt = false)

    override fun encode(data: ByteArray): ByteArray {
        val nonce = SecureEntropy.bytes(24)
        require(data.size <= Int.MAX_VALUE - nonce.size)
        return transform(nonce, data, 0, nonce.size).also { nonce.copyInto(it) }
    }

    override fun decode(data: ByteArray): ByteArray {
        require(data.size >= 24) { "Truncated XChaCha20 packet." }
        return transform(data.copyOfRange(0, 24), data, 24, 0)
    }
}
