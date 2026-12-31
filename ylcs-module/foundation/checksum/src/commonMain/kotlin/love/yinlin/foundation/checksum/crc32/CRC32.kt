package love.yinlin.foundation.checksum.crc32

import love.yinlin.foundation.checksum.Checksum

expect class CRC32() : Checksum<Int> {
    override val value: Int
    fun update(v: Byte): CRC32
    fun update(v1: Byte, v2: Byte): CRC32
    fun update(v1: Byte, v2: Byte, v3: Byte): CRC32
    fun update(vararg arr: Byte): CRC32
    override fun update(data: ByteArray, start: Int, end: Int): CRC32
    override fun reset(): Int
}
