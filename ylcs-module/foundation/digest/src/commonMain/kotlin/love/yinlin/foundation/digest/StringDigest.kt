package love.yinlin.foundation.digest

import love.yinlin.encoding.convert

abstract class StringDigest : Digest {
    abstract fun encode(data: ByteArray): String

    fun encode(data: String): String = encode(data.convert())
}
