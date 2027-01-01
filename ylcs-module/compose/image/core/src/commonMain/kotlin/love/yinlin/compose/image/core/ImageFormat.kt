package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
interface ImageFormat {
    val cache: ImageCache get() = ImageCache.Exact
    val renderer: ImageRender get() = ImageRender.Raster
    val detectionGroups: List<ImageFormatGroup> get() = []
    val detectOutsideGroups: Boolean get() = this !is ImageFormatGroup && detectionGroups.isEmpty()
    val detectBefore: List<ImageFormat> get() = []
    suspend fun detect(probe: ImageProbe): Boolean
    fun create(): ImageDecoder
}
