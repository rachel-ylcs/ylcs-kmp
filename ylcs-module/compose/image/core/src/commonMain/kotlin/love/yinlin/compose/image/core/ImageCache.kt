package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
interface ImageCache {
    fun store(data: ImageData): ImageData?
    fun canReuse(data: ImageData, required: () -> ImageSize): Boolean = false

    companion {
        @Stable
        val Exact: ImageCache = object : ImageCache {
            override fun store(data: ImageData): ImageData = data.cacheData
        }

        @Stable
        val Raster: ImageCache = object : ImageCache {
            override fun store(data: ImageData): ImageData = data.cacheData
            override fun canReuse(data: ImageData, required: () -> ImageSize): Boolean {
                (val width, val height) = required()
                return data.size.width >= width && data.size.height >= height
            }
        }
    }
}
