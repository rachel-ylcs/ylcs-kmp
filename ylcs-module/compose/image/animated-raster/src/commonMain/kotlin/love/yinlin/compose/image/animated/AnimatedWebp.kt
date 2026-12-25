package love.yinlin.compose.image.animated

import love.yinlin.compose.image.core.ImageDecoder
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.standard.Webp

object AnimatedWebp : RasterImageFormat {
    override val id = Webp.AnimatedId

    override fun matches(bytes: ByteArray): Boolean = Webp.matches(bytes) && Webp.hasAnimationFlag(bytes)

    override suspend fun detect(probe: ImageProbe, registeredFormats: List<ImageFormat>): ImageFormat? {
        if (probe.source.inputs.size != 1) return null
        val bytes = probe.input(0).readPrefix(30) ?: return null
        if (!Webp.matches(bytes)) return null
        return if (Webp.hasAnimationFlag(bytes)) this else registeredFormats.firstOrNull { it.id == Webp.Id }
    }

    override fun create(): ImageDecoder = ImageDecoder { request ->
        val raster = request.raster
        val platform = animatedRasterPlatform
        val animated = request.source.options.animated
        if (platform == null || !animated) raster.decodeInput(animated)
        else {
            val bytes = requireNotNull(request.input(0).readByteArray()) { "Animation requires encoded bytes" }
            require(bytes.size in 1 .. request.maxSourceBytes)
            raster.decodeSequence(bytes.size.toLong(), bytes) { platform.openWebp(bytes, raster) }
        }
    }
}
