package love.yinlin.foundation.digest.sha2

import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.WindowsDigestSession

internal actual class Sha256Stream actual constructor(type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val session: DigestSession<ByteArray, ByteArray> = when (type) {
        SHA2.BitType.B224 -> KotlinSha256Stream(type)
        SHA2.BitType.B256 -> WindowsDigestSession("SHA256", 32)
        else -> error("Invalid SHA-2 type")
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start != end) session.update(data, start, end)
    }

    actual override fun result(): ByteArray = session.finish()

    actual override fun clear() = session.close()
}
