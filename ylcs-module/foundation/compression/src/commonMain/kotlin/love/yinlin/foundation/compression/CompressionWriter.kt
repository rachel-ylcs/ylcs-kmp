package love.yinlin.foundation.compression

import love.yinlin.bit.byte0
import love.yinlin.bit.byte1
import love.yinlin.bit.byte2
import love.yinlin.bit.byte3

internal interface CompressionWriter {
    fun writeByte(value: Int)
    fun write(data: ByteArray, offset: Int, count: Int)

    fun writeShortLE(value: Int) {
        writeByte(value.byte0.toInt())
        writeByte(value.byte1.toInt())
    }

    fun writeIntLE(value: Int) {
        writeByte(value.byte0.toInt())
        writeByte(value.byte1.toInt())
        writeByte(value.byte2.toInt())
        writeByte(value.byte3.toInt())
    }

    fun writeIntBE(value: Int) {
        writeByte(value.byte3.toInt())
        writeByte(value.byte2.toInt())
        writeByte(value.byte1.toInt())
        writeByte(value.byte0.toInt())
    }
}
