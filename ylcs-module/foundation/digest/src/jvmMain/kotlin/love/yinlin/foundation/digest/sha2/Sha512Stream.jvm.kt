package love.yinlin.foundation.digest.sha2

import java.security.MessageDigest
import love.yinlin.foundation.digest.DigestSession

internal actual class Sha512Stream actual constructor(type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val digest: MessageDigest

    init {
        require(type == SHA2.BitType.B384 || type == SHA2.BitType.B512)
        digest = MessageDigest.getInstance(if (type == SHA2.BitType.B384) "SHA-384" else "SHA-512")
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start == end) return
        digest.update(data, start, end - start)
    }

    actual override fun result(): ByteArray = digest.digest()

    actual override fun clear() = digest.reset()
}
