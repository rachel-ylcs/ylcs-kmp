package love.yinlin.foundation.digest

import love.yinlin.encoding.convert

abstract class IntegerDigest<T : Number> : Digest {
    abstract fun hash(data: ByteArray): T

    fun hash(data: String): T = hash(data.convert())
}
