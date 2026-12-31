package love.yinlin.foundation.digest.sha2

import love.yinlin.foundation.digest.DigestSession
import love.yinlin.platform.harmony.core.CryptoDigest

internal actual class Sha256Stream actual constructor(private val type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val digest: CryptoDigest

    init {
        require(type == SHA2.BitType.B224 || type == SHA2.BitType.B256)
        digest = CryptoDigest(if (type == SHA2.BitType.B224) "SHA224" else "SHA256")
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start != end) digest.update(data, start, end)
    }

    actual override fun result(): ByteArray {
        val result = digest.finish()
        check(result.size == type.bits / 8) { "Unexpected SHA-${type.bits} digest length: ${result.size}" }
        return result
    }

    actual override fun clear() = digest.close()
}
