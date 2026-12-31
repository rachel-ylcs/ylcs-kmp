package love.yinlin.foundation.digest.sha3

import java.security.MessageDigest
import love.yinlin.exception.catchingDefault
import love.yinlin.foundation.digest.DigestSession

internal actual class Sha3Stream actual constructor(type: SHA3.BitType) : DigestSession<ByteArray, ByteArray>() {
    private val session: DigestSession<ByteArray, ByteArray> = catchingDefault(default = { KotlinSha3Stream(type) }) {
        NativeSession(type)
    }

    actual override fun sizeOf(data: ByteArray): Int = data.size

    actual override fun absorb(data: ByteArray, start: Int, end: Int) {
        if (start != end) session.update(data, start, end)
    }

    actual override fun result(): ByteArray = session.finish()

    actual override fun clear() = session.close()

    private class NativeSession(type: SHA3.BitType) : DigestSession<ByteArray, ByteArray>() {
        private val digest = MessageDigest.getInstance(
            when (type) {
                SHA3.BitType.B224 -> "SHA3-224"
                SHA3.BitType.B256 -> "SHA3-256"
                SHA3.BitType.B384 -> "SHA3-384"
                SHA3.BitType.B512 -> "SHA3-512"
            }
        )

        override fun sizeOf(data: ByteArray): Int = data.size

        override fun absorb(data: ByteArray, start: Int, end: Int) {
            if (start == end) return
            digest.update(data, start, end - start)
        }

        override fun result(): ByteArray = digest.digest()

        override fun clear() = digest.reset()
    }
}
