package love.yinlin.foundation.digest.sha2

import love.yinlin.foundation.digest.DigestSession

internal expect class Sha256Stream(type: SHA2.BitType) : DigestSession<ByteArray, ByteArray> {
    override fun sizeOf(data: ByteArray): Int
    override fun absorb(data: ByteArray, start: Int, end: Int)
    override fun result(): ByteArray
    override fun clear()
}
