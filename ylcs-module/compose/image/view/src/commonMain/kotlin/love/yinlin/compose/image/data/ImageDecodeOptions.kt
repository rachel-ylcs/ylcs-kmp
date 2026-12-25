package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.data.ImageQuality
import love.yinlin.compose.image.core.ImageSize

@Stable
internal data class ImageDecodeOptions(
    val targetSize: IntSize? = null,
    val scaleToFill: Boolean = false,
    val animated: Boolean = true,
    val quality: ImageQuality = ImageQuality.Medium,
    val hardwareAllowed: Boolean = false,
    val maxDecodePixels: Long,
) {
    init {
        require(targetSize == null || (targetSize.width > 0 && targetSize.height > 0))
    }

    fun sampledSize(original: IntSize): IntSize {
        val source = ImageSize(original.width, original.height)
        val target = targetSize?.let { ImageSize(it.width, it.height) }
        val sampled = source.sampled(target, scaleToFill, maxDecodePixels)
        return IntSize(sampled.width, sampled.height)
    }
}
