package love.yinlin.foundation.checksum.adler32

import love.yinlin.foundation.checksum.Checksum

expect class Adler32() : Checksum<Int> {
    override val value: Int
    fun update(v: Byte): Adler32
    fun update(v1: Byte, v2: Byte): Adler32
    fun update(v1: Byte, v2: Byte, v3: Byte): Adler32
    fun update(vararg arr: Byte): Adler32
    override fun update(data: ByteArray, start: Int, end: Int): Adler32
    override fun reset(): Int
}
