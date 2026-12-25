package love.yinlin.compose.image.core

interface ImageFormat {
    /** Optional format identity for direct dispatch from another registered format. */
    val id: String? get() = null
    val cache: ImageCache get() = ImageCache.Exact
    val renderer: ImageRender get() = ImageRender.Raster
    /** Registered formats are provided in detection order. A match must be one of those instances. */
    suspend fun detect(probe: ImageProbe, registeredFormats: List<ImageFormat>): ImageFormat?
    fun create(): ImageDecoder
}
