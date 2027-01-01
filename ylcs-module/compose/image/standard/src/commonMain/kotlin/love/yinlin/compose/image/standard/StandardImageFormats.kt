package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageFormat

@Stable
object StandardImageFormats {
    val formats: List<ImageFormat> = [Webp, Bmp, Png, Jpeg]
}
