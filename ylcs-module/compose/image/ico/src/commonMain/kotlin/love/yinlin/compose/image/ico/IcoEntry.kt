package love.yinlin.compose.image.ico

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageSize

@Stable
data class IcoEntry(val size: ImageSize, val depth: Int, val offset: Int, val length: Int) {
    val area: Int get() = size.width * size.height
}
