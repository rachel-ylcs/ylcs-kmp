package love.yinlin.foundation.digest.sha2

import love.yinlin.foundation.digest.DigestSession
import love.yinlin.foundation.digest.WindowsDigestSession

internal actual class Sha512Stream actual constructor(type: SHA2.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val session: DigestSession<ByteArray, ByteArray> = when (type) {
        SHA2.BitType.B384 -> WindowsDigestSession("SHA384", 48)
        SHA2.BitType.B512 -> WindowsDigestSession("SHA512", 64)
        else -> error("Invalid SHA-2 type")
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start != end) session.update(data, start, end)
    }

    actual override fun result(): ByteArray = session.finish()

    actual override fun clear() = session.close()
}
