package love.yinlin.compose.image.svg

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageSize

@Stable
internal class SvgImageData(override val size: ImageSize, override val byteCount: Long, val root: SvgDrawNode?) : ImageData {
    override val originalSize: ImageSize = size
}
