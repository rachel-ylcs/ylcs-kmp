package love.yinlin.compose.image.core

/** Shared detection for formats that recognize a single encoded raster resource. */
interface RasterImageFormat : ImageFormat {
    override val cache: ImageCache get() = ImageCache.Raster

    fun matches(bytes: ByteArray): Boolean

    override suspend fun detect(probe: ImageProbe, registeredFormats: List<ImageFormat>): ImageFormat? {
        if (probe.source.inputs.size != 1) return null
        val header = probe.input(0).readPrefix(32) ?: return null
        return takeIf { matches(header) }
    }

    override fun create(): ImageDecoder = ImageDecoder { it.raster.decodeInput() }
}
