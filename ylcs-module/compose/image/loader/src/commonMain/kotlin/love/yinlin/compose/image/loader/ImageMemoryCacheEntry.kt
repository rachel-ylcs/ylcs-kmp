package love.yinlin.compose.image.loader

import androidx.compose.runtime.Stable

@Stable
internal data class ImageMemoryCacheEntry(val group: String, val result: ImageResult)
