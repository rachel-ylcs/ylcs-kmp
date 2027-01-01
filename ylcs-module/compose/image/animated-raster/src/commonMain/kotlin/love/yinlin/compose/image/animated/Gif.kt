package love.yinlin.compose.image.animated

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.RasterImageFormat

@Stable
object Gif : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = ImageProbe.matchSignature(bytes, 0, "GIF87a") || ImageProbe.matchSignature(bytes, 0, "GIF89a")

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val raster = request.raster
        val platform = AnimatedRasterPlatform()
        val animated = request.source.options.animated

        if (!platform.supported || !animated) raster.decodeInput(animated)
        else {
            val bytes = requireNotNull(request.input(0).readByteArray()) { "Animation requires encoded bytes" }
            require(bytes.size in 1 .. request.maxSourceBytes)
            raster.decodeSequence(bytes.size.toLong(), bytes) { platform.openGif(bytes, raster) }
        }
    }
}
