package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
interface ImageData {
    val size: ImageSize
    val originalSize: ImageSize
    val byteCount: Long
    val isAnimated: Boolean get() = false
    val cacheData: ImageData get() = this
}
