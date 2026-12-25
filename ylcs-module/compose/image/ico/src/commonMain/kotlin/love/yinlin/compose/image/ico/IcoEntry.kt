package love.yinlin.compose.image.ico

import love.yinlin.compose.image.core.ImageSize

data class IcoEntry(val size: ImageSize, val depth: Int, val offset: Int, val length: Int) {
    val area: Int get() = size.width * size.height
}
