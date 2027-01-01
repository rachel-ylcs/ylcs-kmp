package love.yinlin.compose.image.loader

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.graphics.ImageQuality
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.core.ImageSize

@Stable
data class ImageRequest(
    val source: ImageSource,
    val version: String? = source.options.key,
    val targetSize: IntSize? = null,
    val scaleToFill: Boolean = false,
    val animated: Boolean = source.options.animated,
    val diskCache: Boolean = source.options.diskCache,
    val quality: ImageQuality = source.options.quality,
    val hardwareAllowed: Boolean = false,
) {
    init {
        require(targetSize == null || (targetSize.width > 0 && targetSize.height > 0))
    }

    internal fun resultKeyForGroup(group: String): String = "$group:${targetSize?.width}:${targetSize?.height}:$scaleToFill"

    fun sourceKey(inputKey: String): String = if (version == null) "s:$inputKey" else "${inputKey.length}:$inputKey:$version"

    fun cacheGroup(sourceKey: String): String = "$sourceKey:$animated:$quality:$hardwareAllowed"

    fun resultKey(sourceKey: String): String = resultKeyForGroup(cacheGroup(sourceKey))

    fun sameContent(other: ImageRequest): Boolean = source == other.source && version == other.version && animated == other.animated && quality == other.quality && hardwareAllowed == other.hardwareAllowed

    fun canReuse(result: ImageResult, maxDecodePixels: Long): Boolean = result.cache.canReuse(result.data) {
        val target = targetSize?.let { ImageSize(it.width, it.height) }
        result.data.originalSize.sampled(target, scaleToFill, maxDecodePixels)
    }
}
