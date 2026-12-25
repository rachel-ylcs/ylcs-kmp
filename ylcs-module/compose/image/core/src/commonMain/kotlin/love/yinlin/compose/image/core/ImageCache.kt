package love.yinlin.compose.image.core

interface ImageCache {
    fun store(data: ImageData): ImageData?
    fun canReuse(data: ImageData, required: () -> ImageSize): Boolean = false

    companion object {
        val Exact: ImageCache = object : ImageCache {
            override fun store(data: ImageData): ImageData = data.forCache()
        }

        val Raster: ImageCache = object : ImageCache {
            override fun store(data: ImageData): ImageData = data.forCache()
            override fun canReuse(data: ImageData, required: () -> ImageSize): Boolean {
                val size = required()
                return data.size.width >= size.width && data.size.height >= size.height
            }
        }
    }
}
