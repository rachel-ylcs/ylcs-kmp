package love.yinlin.compose.image.core

interface ImageFormat {
    val cache: ImageCache get() = ImageCache.Exact
    val renderer: ImageRender get() = ImageRender.Raster
    /** Registered base formats whose groups can handle this format. */
    val detectionGroups: List<ImageFormatGroup> get() = []
    /** Whether to probe this format if no group recognizes the input. */
    val detectOutsideGroups: Boolean get() = this !is ImageFormatGroup && detectionGroups.isEmpty()
    /** Registered formats that should be probed after this format within a shared group. */
    val detectBefore: List<ImageFormat> get() = []
    /** Returns whether this format can decode the given input. */
    suspend fun detect(probe: ImageProbe): Boolean
    fun create(): ImageDecoder
}
