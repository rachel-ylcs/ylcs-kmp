package love.yinlin.foundation.digest

import love.yinlin.io.IncrementalSession

expect class MD5() : ByteDigest, IncrementalDigest<ByteArray, ByteArray> {
    constructor(half: Boolean)
    override fun newDigest(): IncrementalSession<ByteArray, ByteArray>
    override fun encode(data: ByteArray): ByteArray
}
