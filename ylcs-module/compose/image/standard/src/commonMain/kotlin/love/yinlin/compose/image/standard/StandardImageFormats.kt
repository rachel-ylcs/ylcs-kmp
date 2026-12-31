package love.yinlin.compose.image.standard

import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.svg.SvgImageFormat

object StandardImageFormats {
    val formats: List<ImageFormat> = [Webp, Bmp, Png, Jpeg, SvgImageFormat]
}
