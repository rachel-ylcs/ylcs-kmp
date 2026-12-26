package love.yinlin.compose.image.animated

import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.compose.image.core.matchesImageSignature

object Gif : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = bytes.matchesImageSignature(0, "GIF87a") || bytes.matchesImageSignature(0, "GIF89a")

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val raster = request.raster
        val platform = animatedRasterPlatform
        val animated = request.source.options.animated
        if (platform == null || !animated) raster.decodeInput(animated)
        else {
            val bytes = requireNotNull(request.input(0).readByteArray()) { "Animation requires encoded bytes" }
            require(bytes.size in 1 .. request.maxSourceBytes)
            raster.decodeSequence(bytes.size.toLong(), bytes) { platform.openGif(bytes, raster) }
        }
    }
}
