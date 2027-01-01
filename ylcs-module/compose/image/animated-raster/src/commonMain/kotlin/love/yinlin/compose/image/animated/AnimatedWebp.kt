package love.yinlin.compose.image.animated

import androidx.compose.runtime.Stable
import love.yinlin.bit.anyFlag
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.compose.image.standard.Webp

@Stable
object AnimatedWebp : RasterImageFormat {
    override val detectionGroups: List<ImageFormatGroup> = [Webp]
    override val detectBefore: List<ImageFormat> = [Webp]

    override fun matches(bytes: ByteArray): Boolean = bytes.size >= 30 && Webp.matches(bytes) && ImageProbe.matchSignature(bytes, 12, "VP8X") && bytes[20].toInt().anyFlag(2)

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val raster = request.raster
        val platform = AnimatedRasterPlatform()
        val animated = request.source.options.animated

        if (!platform.supported || !animated) raster.decodeInput(animated)
        else {
            val bytes = requireNotNull(request.input(0).readByteArray()) { "Animation requires encoded bytes" }
            require(bytes.size in 1 .. request.maxSourceBytes)
            raster.decodeSequence(bytes.size.toLong(), bytes) { platform.openWebp(bytes, raster) }
        }
    }
}
