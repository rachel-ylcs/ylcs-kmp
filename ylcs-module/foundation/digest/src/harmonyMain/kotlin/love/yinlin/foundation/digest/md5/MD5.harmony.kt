package love.yinlin.foundation.digest.md5

import love.yinlin.foundation.digest.ByteDigest
import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.io.IncrementalSession
import love.yinlin.platform.harmony.core.CryptoDigest

actual class MD5 actual constructor(private val half: Boolean) : ByteDigest(), IncrementalDigest<ByteArray, ByteArray> {
    actual constructor() : this(false)

    private class Session(private val half: Boolean) : DigestSession<ByteArray, ByteArray>() {
        private val digest = CryptoDigest("MD5")

        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            if (start == end) return
            digest.update(data, start, end)
        }

        override fun result(): ByteArray {
            val result = digest.finish()
            check(result.size == 16) { "Unexpected MD5 digest length: ${result.size}" }
            return if (half) result.copyOfRange(4, 12) else result
        }

        override fun clear() {
            digest.close()
        }
    }

    actual override fun newDigest(): IncrementalSession<ByteArray, ByteArray> = Session(half)

    actual override fun encode(data: ByteArray): ByteArray = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
