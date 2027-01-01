package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.RasterImageFormat

@Stable
object Png : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = bytes.size >= 8 && bytes[0] == 0x89.toByte() && ImageProbe.matchSignature(bytes, 1, "PNG") && bytes[4] == 13.toByte() && bytes[5] == 10.toByte() && bytes[6] == 26.toByte() && bytes[7] == 10.toByte()
}
