package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ColorFilter
import love.yinlin.compose.graphics.ImageQuality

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
        @Stable
        val Default: ImageOptions = ImageOptions()

        @Stable
        val Zoom: ImageOptions = ImageOptions(zoom = true)

        @Stable
        val Circular: ImageOptions = ImageOptions(circular = true)

        @Stable
        val DisableAnimate: ImageOptions = ImageOptions(animated = false)

        @Stable
        fun quality(value: ImageQuality): ImageOptions = ImageOptions(quality = value)

        @Stable
        fun colorFilter(colorFilter: ColorFilter): ImageOptions = ImageOptions(colorFilter = colorFilter)
    }
}
