package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.RasterImageFormat

@Stable
object Webp : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = ImageProbe.matchSignature(bytes, 0, "RIFF") && ImageProbe.matchSignature(bytes, 8, "WEBP")
}
