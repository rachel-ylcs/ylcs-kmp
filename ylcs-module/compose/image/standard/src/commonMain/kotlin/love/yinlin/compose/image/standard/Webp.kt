package love.yinlin.compose.image.standard

import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.RasterImageFormat
import love.yinlin.compose.image.core.matchesImageSignature

object Webp : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = bytes.matchesImageSignature(0, "RIFF") && bytes.matchesImageSignature(8, "WEBP")
}
