package love.yinlin.foundation.digest

internal expect class Sha3Stream(type: SHA3.BitType) : DigestSession<ByteArray, ByteArray> {
    override fun sizeOf(data: ByteArray): Int
    override fun absorb(data: ByteArray, start: Int, end: Int)
    override fun result(): ByteArray
    override fun clear()
}
