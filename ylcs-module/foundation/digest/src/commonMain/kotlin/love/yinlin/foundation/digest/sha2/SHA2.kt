package love.yinlin.foundation.digest.sha2

import love.yinlin.foundation.digest.ByteDigest
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.io.IncrementalSession

class SHA2(private val type: BitType = BitType.B256) : ByteDigest(), IncrementalDigest<ByteArray, ByteArray> {
    enum class BitType(val bits: Int) {
        B224(224),
        B256(256),
        B384(384),
        B512(512)
    }

    override fun newDigest(): IncrementalSession<ByteArray, ByteArray> = when (type) {
        BitType.B224, BitType.B256 -> Sha256Stream(type)
        BitType.B384, BitType.B512 -> Sha512Stream(type)
    }

    override fun encode(data: ByteArray): ByteArray = newDigest().use {
        it.update(data, 0, data.size)
        it.finish()
    }
}
