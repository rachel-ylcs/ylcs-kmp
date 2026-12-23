package love.yinlin.foundation.checksum

expect class Adler32() {
    val value: Int
    fun update(v: Byte): Adler32
    fun update(v1: Byte, v2: Byte): Adler32
    fun update(v1: Byte, v2: Byte, v3: Byte): Adler32
    fun update(vararg arr: Byte): Adler32
    fun update(data: ByteArray, start: Int, end: Int): Adler32
    fun reset(): Int
}
