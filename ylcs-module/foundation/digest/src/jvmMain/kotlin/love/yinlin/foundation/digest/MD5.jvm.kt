package love.yinlin.foundation.digest

import love.yinlin.io.IncrementalSession
import java.security.MessageDigest

actual class MD5 actual constructor(private val half: Boolean) : ByteDigest(), IncrementalDigest<ByteArray, ByteArray> {
    actual constructor() : this(false)

    private class Session(private val digest: MessageDigest, private val half: Boolean) : DigestSession<ByteArray, ByteArray>() {
        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            if (start == end) return
            digest.update(data, start, end - start)
        }

        override fun result(): ByteArray {
            val result = digest.digest()
            return if (half) result.copyOfRange(4, 12) else result
        }

        override fun clear() {
            digest.reset()
        }
    }

    actual override fun newDigest(): IncrementalSession<ByteArray, ByteArray> = Session(MessageDigest.getInstance("MD5"), half)

    actual override fun encode(data: ByteArray): ByteArray = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
