package love.yinlin.compose.image.animated

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.bit.anyFlag
import love.yinlin.bit.pack
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian

@Stable
class WebpInfo(bytes: ByteArray, firstFrameOnly: Boolean = false) {
    companion object {
        private const val RIFF = 0x52494646
        private const val WEBP = 0x57454250
        private const val VP8X = 0x56503858
        private const val VP8 = 0x56503820
        private const val VP8L = 0x5650384c
        private const val ALPH = 0x414c5048
        private const val ANIM = 0x414e494d
        private const val ANMF = 0x414e4d46

        private fun ByteArrayIO.readUInt24(offset: Int): Int = readUByte(offset + 2).toUShort() pack readUShort(offset, Endian.LITTLE)

        private fun validateWebpFrame(input: ByteArrayIO, start: Int, end: Int) {
            var offset = start
            var pixels = false

            while (offset < end) {
                require(end - offset >= 8)

                val tag = input.readInt(offset)
                val length = input.readUInt(offset + 4, Endian.LITTLE).toLong()
                require(length > 0 && length <= end.toLong() - offset - 8)

                when (tag) {
                    ALPH -> require(!pixels)
                    VP8, VP8L -> {
                        require(!pixels)
                        pixels = true
                    }
                    else -> error("Invalid WebP frame chunk")
                }

                val next = offset.toLong() + 8 + length + (length and 1)
                require(next <= end)
                offset = next.toInt()
            }
            require(pixels)
        }
    }

    val size: ImageSize
    val background: Int
    val frames: List<WebpFrame>
    val repeatCount: Int

    init {
        val input = ByteArrayIO(bytes)
        require(input.readInt(0) == RIFF && input.readInt(8) == WEBP)
        require(input.readUInt(4, Endian.LITTLE).toLong() + 8 == bytes.size.toLong()) { "Truncated WebP RIFF" }

        var offset = 12
        var canvasSize: ImageSize? = null
        var color = 0
        var repeats = 0
        var animated = false
        var animationHeader = false
        val result: MutableList<WebpFrame> = []

        while (offset < bytes.size) {
            val tag = input.readInt(offset)
            val length = input.readUInt(offset + 4, Endian.LITTLE).toLong()
            require(length <= bytes.size.toLong() - offset - 8) { "Truncated WebP chunk" }

            val begin = offset + 8
            when (tag) {
                VP8X -> {
                    require(length == 10L && canvasSize == null)
                    animated = input.readUByte(begin).toInt().anyFlag(2)
                    canvasSize = ImageSize(input.readUInt24(begin + 4) + 1, input.readUInt24(begin + 7) + 1)
                }
                ANIM -> {
                    require(length == 6L && animated && !animationHeader)
                    color = input.readInt(begin, Endian.LITTLE)

                    val loops = input.readUShort(begin + 4, Endian.LITTLE).toInt()
                    repeats = if (loops == 0) -1 else loops - 1
                    animationHeader = true
                }
                ANMF -> {
                    require(length > 16L && animated && animationHeader)
                    (val canvasWidth = width, val canvasHeight = height) = checkNotNull(canvasSize)

                    val x = input.readUInt24(begin) * 2
                    val y = input.readUInt24(begin + 3) * 2
                    val width = input.readUInt24(begin + 6) + 1
                    val height = input.readUInt24(begin + 9) + 1
                    val duration = RasterFrames.normalizedDuration(input.readUInt24(begin + 12))
                    val flags = input.readUByte(begin + 15).toInt()
                    require(!flags.anyFlag(0xfc) && width <= canvasWidth - x && height <= canvasHeight - y)

                    validateWebpFrame(input, begin + 16, begin + length.toInt())
                    result += WebpFrame(x, y, width, height, duration, flags.anyFlag(1), !flags.anyFlag(2), begin + 16, length.toInt() - 16)

                    if (firstFrameOnly) break

                    require(result.size <= 10000) { "WebP has too many frames" }
                }
            }

            val next = offset.toLong() + 8 + length + (length and 1)
            require(next <= bytes.size) { "Missing WebP chunk padding" }
            offset = next.toInt()
        }

        require(animated && animationHeader && result.isNotEmpty()) { "Not an animated WebP" }

        size = checkNotNull(canvasSize)
        background = color
        repeatCount = repeats
        frames = result
    }
}
