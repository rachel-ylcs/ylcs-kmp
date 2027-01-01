package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import kotlin.math.abs

@Stable
object Bmp : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = bytes.size >= 2 && bytes[0] == 66.toByte() && bytes[1] == 77.toByte()

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val context = request.raster
        val bytes = requireNotNull(request.input(0).readByteArray()) { "Raster decoding requires encoded bytes" }

        size(bytes).sampled(context.targetSize, context.scaleToFill, context.maxDecodePixels)
        context.decodeEncoded(bytes)
    }

    private fun size(bytes: ByteArray): ImageSize {
        require(matches(bytes) && bytes.size >= 26) { "Invalid BMP header" }

        val input = ByteArrayIO(bytes)
        val headerSize = input.readUInt(14, Endian.LITTLE).toLong()
        require((headerSize == 12L || headerSize >= 16L) && headerSize <= bytes.size.toLong() - 14) { "Invalid BMP DIB header" }

        val offset = input.readUInt(10, Endian.LITTLE).toLong()
        require(offset >= 14L + headerSize && offset < bytes.size) { "Invalid BMP pixel offset" }

        val fileSize = input.readUInt(2, Endian.LITTLE).toLong()
        require(fileSize == 0L || fileSize in offset + 1 .. bytes.size.toLong()) { "Truncated BMP" }

        val core = headerSize == 12L
        val width = if (core) input.readUShort(18, Endian.LITTLE).toInt() else input.readInt(18, Endian.LITTLE)
        val height = if (core) input.readUShort(20, Endian.LITTLE).toInt() else input.readInt(22, Endian.LITTLE)
        val planes = input.readUShort(if (core) 22 else 26, Endian.LITTLE).toInt()
        require(width > 0 && height != 0 && height != Int.MIN_VALUE && planes == 1) { "Invalid BMP dimensions or planes" }

        return ImageSize(width, abs(height))
    }
}
