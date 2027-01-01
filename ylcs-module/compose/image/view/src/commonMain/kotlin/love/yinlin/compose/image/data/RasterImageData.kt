package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.decoder.RasterPlatform

@Stable
internal class RasterImageData(
    val image: ImageBitmap,
    original: IntSize,
    val animation: ImageAnimationData? = null,
) : ImageData {
    override val size = ImageSize(image.width, image.height)
    override val originalSize = ImageSize(original.width, original.height)
    override val isAnimated get() = animation != null
    override val byteCount = RasterPlatform.allocationBytes(image) + (animation?.encodedBytes ?: 0L) + (animation?.durations?.size?.toLong() ?: 0L) * 4L
    override val cacheData: RasterImageData get() = if (animation?.platform == null) this else RasterImageData(image, originalSize.asIntSize, animation.cacheData)
}
