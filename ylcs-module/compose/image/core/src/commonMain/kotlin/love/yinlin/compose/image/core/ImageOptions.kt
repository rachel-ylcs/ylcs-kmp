package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ColorFilter
import love.yinlin.compose.data.ImageQuality

@Stable
data class ImageOptions(
    val animated: Boolean = true,
    val zoom: Boolean = false,
    val circular: Boolean = false,
    val quality: ImageQuality = ImageQuality.Medium,
    val colorFilter: ColorFilter? = null,
    val fadeIn: Boolean = true,
    val key: String? = null,
    val diskCache: Boolean = true,
) {
    companion {
        val Default: ImageOptions = ImageOptions()

        val Zoom: ImageOptions = ImageOptions(zoom = true)
        val Circular: ImageOptions = ImageOptions(circular = true)
        val DisableAnimate: ImageOptions = ImageOptions(animated = false)

        fun quality(value: ImageQuality): ImageOptions = ImageOptions(quality = value)
        fun colorFilter(colorFilter: ColorFilter): ImageOptions = ImageOptions(colorFilter = colorFilter)
    }
}
