package love.yinlin.foundation.digest.sha2

import java.security.MessageDigest
import love.yinlin.foundation.digest.DigestSession

internal actual class Sha256Stream actual constructor(type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val digest: MessageDigest

    init {
        require(type == SHA2.BitType.B224 || type == SHA2.BitType.B256)
        digest = MessageDigest.getInstance(if (type == SHA2.BitType.B224) "SHA-224" else "SHA-256")
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start == end) return
        digest.update(data, start, end - start)
    }

    actual override fun result(): ByteArray = digest.digest()

    actual override fun clear() = digest.reset()
}
