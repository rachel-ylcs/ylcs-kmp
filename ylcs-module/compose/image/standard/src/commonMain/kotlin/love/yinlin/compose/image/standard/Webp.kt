package love.yinlin.compose.image.standard

import love.yinlin.bit.anyFlag
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.matchesImageSignature

object Webp : RasterImageFormat {
    const val Id = "webp"
    const val AnimatedId = "webp:animated"
    override val id = Id

    override fun matches(bytes: ByteArray): Boolean = bytes.matchesImageSignature(0, "RIFF") && bytes.matchesImageSignature(8, "WEBP")

    fun hasAnimationFlag(bytes: ByteArray): Boolean =
        bytes.size >= 30 && bytes.matchesImageSignature(12, "VP8X") && bytes[20].toInt().anyFlag(2)

    override suspend fun detect(probe: ImageProbe, registeredFormats: List<ImageFormat>): ImageFormat? {
        if (probe.source.inputs.size != 1) return null
        val bytes = probe.input(0).readPrefix(30) ?: return null
        if (!matches(bytes)) return null
        if (!hasAnimationFlag(bytes)) return this
        return registeredFormats.firstOrNull { it.id == AnimatedId } ?: this
    }
}
