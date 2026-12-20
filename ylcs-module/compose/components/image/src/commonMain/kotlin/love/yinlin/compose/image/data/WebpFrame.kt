package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable
import love.yinlin.bit.byte0
import love.yinlin.bit.byte1
import love.yinlin.bit.byte2
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

@Stable
internal class WebpFrame(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val duration: Int,
    val dispose: Boolean,
    val blend: Boolean,
    private val offset: Int,
    private val length: Int,
) {
    companion {
        private val RIFF: ByteArray = [0x52, 0x49, 0x46, 0x46]
        private val WEBP_VP8X: ByteArray = [0x57, 0x45, 0x42, 0x50, 0x56, 0x50, 0x38, 0x58]

        context(io: ByteArrayIO)
        private fun writeUInt24(offset: Int, value: Int) {
            io.writeByte(offset, value.byte0)
            io.writeByte(offset + 1, value.byte1)
            io.writeByte(offset + 2, value.byte2)
        }
    }

    val encodedSize: Int get() = 30 + length

    fun encodeInto(bytes: ByteArray, destination: ByteArray) {
        with(ByteArrayIO(destination)) {
            require(destination.size >= encodedSize)
            writeByteArray(0, RIFF)
            writeInt(4, 22 + length, Endian.LITTLE)
            writeByteArray(8, WEBP_VP8X)
            writeInt(16, 10, Endian.LITTLE)
            writeInt(20, 0x10, Endian.LITTLE) // 缓冲区跨帧复用，必须重置 VP8X 的保留位。
            writeUInt24(24, width - 1)
            writeUInt24(27, height - 1)
            writeByteArray(30, bytes, offset, offset + length)
        }
    }
}
