package love.yinlin.foundation.digest.sha3

import love.yinlin.exception.catchingDefault
import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.WindowsDigestSession

internal actual class Sha3Stream actual constructor(type: SHA3.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val session: DigestSession<ByteArray, ByteArray> = when (type) {
        SHA3.BitType.B224 -> KotlinSha3Stream(type)
        SHA3.BitType.B256 -> nativeOrFallback("SHA3-256", type)
        SHA3.BitType.B384 -> nativeOrFallback("SHA3-384", type)
        SHA3.BitType.B512 -> nativeOrFallback("SHA3-512", type)
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start != end) session.update(data, start, end)
    }

    actual override fun result(): ByteArray = session.finish()

    actual override fun clear() = session.close()

    companion {
        // Windows 11 23H2 之前不支持 CNG SHA3
        private fun nativeOrFallback(algorithm: String, type: SHA3.BitType): DigestSession<ByteArray, ByteArray> = catchingDefault(default = { KotlinSha3Stream(type) }) {
            WindowsDigestSession(algorithm, type.bits / 8)
        }
    }
}
