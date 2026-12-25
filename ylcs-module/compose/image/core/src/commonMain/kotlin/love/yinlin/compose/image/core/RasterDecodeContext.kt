package love.yinlin.compose.image.core

/** Raster operations implemented by the active platform backend. */
interface RasterDecodeContext {
    val targetSize: ImageSize?
    val scaleToFill: Boolean
    val maxDecodePixels: Long

    suspend fun decodeInput(animated: Boolean = false): ImageData
    suspend fun decodeEncoded(bytes: ByteArray, originalSize: ImageSize? = null): ImageData
    suspend fun decodePixels(pixels: IntArray, size: ImageSize, originalSize: ImageSize): ImageData
    fun openFrames(bytes: ByteArray): RasterFrames
    suspend fun decodeSequence(retainedBytes: Long, encoded: ByteArray = ByteArray(0), open: suspend () -> RasterFrames): ImageData
}
