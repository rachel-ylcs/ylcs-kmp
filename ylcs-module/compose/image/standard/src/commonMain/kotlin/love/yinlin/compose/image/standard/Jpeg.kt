package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageFormatGroup
import love.yinlin.compose.image.core.RasterImageFormat

@Stable
object Jpeg : RasterImageFormat, ImageFormatGroup {
    override fun matches(bytes: ByteArray): Boolean = bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte()
}
