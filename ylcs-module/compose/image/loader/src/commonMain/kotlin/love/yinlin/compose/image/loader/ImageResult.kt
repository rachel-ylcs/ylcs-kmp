package love.yinlin.compose.image.loader

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageRender

@Stable
class ImageResult internal constructor(
    val data: ImageData,
    val cache: ImageCache,
    val renderer: ImageRender,
    val isMemoryCacheHit: Boolean = false,
) {
    val originalSize = IntSize(data.originalSize.width, data.originalSize.height)
    val size = IntSize(data.size.width, data.size.height)
    val isAnimated get() = data.isAnimated
    val byteCount get() = data.byteCount

    internal fun forCache(): ImageResult? = cache.store(data)?.let { ImageResult(it, cache, renderer, isMemoryCacheHit = true) }
}
