package love.yinlin.foundation.digest.md5

import love.yinlin.foundation.digest.ByteDigest
import love.yinlin.foundation.digest.IncrementalDigest
import love.yinlin.io.IncrementalSession

expect class MD5() : ByteDigest, IncrementalDigest<ByteArray, ByteArray> {
    constructor(half: Boolean)
    override fun newDigest(): IncrementalSession<ByteArray, ByteArray>
    override fun encode(data: ByteArray): ByteArray
}
