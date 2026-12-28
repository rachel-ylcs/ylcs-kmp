package love.yinlin.compose.image

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageAnimationData
import love.yinlin.compose.image.loader.ImageRequest
import love.yinlin.compose.image.loader.ImageDecodeSession
import love.yinlin.compose.image.loader.ImageProgress
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.compose.image.data.RasterImageData
import love.yinlin.compose.image.decoder.RasterDecoder
import love.yinlin.compose.image.decoder.rasterPlatform
import love.yinlin.foundation.fs.File
import love.yinlin.exception.cleaning
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageInputResult
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.RasterDecodeContext

internal class ImageLoadSession(
    private val request: ImageRequest,
    override val maxSourceBytes: Int,
    override val maxDecodePixels: Long,
    override val temporaryDirectory: File?,
    private val fetch: suspend (Int, Int, Boolean, (ImageProgress) -> Unit) -> ImageInputResult,
    private val progress: (ImageProgress) -> Unit,
) : ImageDecodeSession, RasterDecodeContext {
    override val source = ImageSource(
        request.source.inputs,
        request.source.options.copy(animated = request.animated, quality = request.quality),
    )
    override val raster: RasterDecodeContext get() = this
    override val targetSize = request.targetSize?.let { ImageSize(it.width, it.height) }
    override val scaleToFill get() = request.scaleToFill

    private val resources = arrayOfNulls<ImageInputResult>(source.inputs.size)
    private var remaining = maxSourceBytes
    private var prefixInput = -1
    private var prefixLimit = 0
    private var prefix: ByteArray? = null

    override suspend fun readPrefix(index: Int, maxBytes: Int): ByteArray? {
        currentCoroutineContext().ensureActive()
        if (prefixInput == index && prefixLimit == maxBytes && index >= 0) return prefix
        val header = input(index).readPrefix(maxBytes)
        prefixInput = index
        prefixLimit = maxBytes
        prefix = header
        return header
    }

    override suspend fun input(index: Int, cacheEncoded: Boolean): ImageInputResult {
        currentCoroutineContext().ensureActive()
        resources[index]?.let { return it }
        require(remaining > 0) { "Image request exceeds the byte budget" }
        val offset = (maxSourceBytes - remaining).toLong()
        val onProgress: (ImageProgress) -> Unit = if (resources.size == 1) progress else { status -> progress(ImageProgress(offset + status.received)) }
        val result = fetch(index, remaining, cacheEncoded, onProgress)
        val bytes = result.byteCount
        if (bytes != null) {
            if (bytes !in 1L .. remaining.toLong()) {
                result.close()
                error("Image input is empty or exceeds the byte budget")
            }
            remaining -= bytes.toInt()
        }
        resources[index] = result
        return result
    }

    private fun options(animated: Boolean = false) = ImageDecodeOptions(
        targetSize = request.targetSize,
        scaleToFill = request.scaleToFill,
        animated = animated,
        quality = request.quality,
        hardwareAllowed = request.hardwareAllowed,
        maxDecodePixels = maxDecodePixels,
    )

    override suspend fun decodeInput(animated: Boolean): ImageData {
        val options = options(animated)
        val bytes = requireNotNull(input(0).readByteArray()) { "Raster decoding requires bytes" }
        require(bytes.size in 1 .. maxSourceBytes)
        return materialize(bytes, bytes.size.toLong()) { rasterPlatform.openEncoded(bytes, options) }
    }

    override suspend fun decodeEncoded(bytes: ByteArray, originalSize: ImageSize?): ImageData {
        require(bytes.size in 1 .. maxSourceBytes)
        val options = options()
        val original = originalSize?.let { IntSize(it.width, it.height) }
        return materialize(bytes, bytes.size.toLong(), original) { rasterPlatform.openEncoded(bytes, options) }
    }

    override suspend fun decodePixels(pixels: IntArray, size: ImageSize, originalSize: ImageSize): ImageData {
        val options = options()
        val pixelsSize = IntSize(size.width, size.height)
        val original = IntSize(originalSize.width, originalSize.height)
        return materialize(ByteArray(0), 0L, original) { rasterPlatform.openPixels(pixels, pixelsSize, options) }
    }

    override fun openFrames(bytes: ByteArray): RasterDecoder = rasterPlatform.openEncoded(bytes, options())

    override suspend fun decodeSequence(retainedBytes: Long, encoded: ByteArray, open: suspend () -> RasterDecoder): ImageData =
        materialize(encoded, retainedBytes, open = open)

    private suspend fun materialize(bytes: ByteArray, encodedSize: Long, originalSize: IntSize? = null, open: suspend () -> RasterDecoder): ImageData {
        val decoder = open()
        return cleaning({
            require(decoder.size.width > 0 && decoder.size.height > 0 && decoder.size.width.toLong() * decoder.size.height <= maxDecodePixels) { "Decoder exceeded the pixel budget" }
            require(decoder.durations.size in 1 .. 10000 && decoder.repeatCount >= -1) { "Invalid decoder frame metadata" }
            val frame = decoder.firstFrame()
            require(frame.width == decoder.size.width && frame.height == decoder.size.height) { "Decoder returned an unexpected frame size" }

            val animation = if (request.animated && decoder.durations.size > 1) ImageAnimationData(
                bytes = bytes,
                encodedBytes = encodedSize,
                size = decoder.size,
                durations = decoder.durations,
                repeatCount = decoder.repeatCount,
                quality = request.quality,
                platform = rasterPlatform.takeAnimation(decoder),
                decoderFactory = open,
            ) else null
            RasterImageData(frame, originalSize ?: decoder.originalSize, animation)
        }, decoder::close)
    }

    override fun close() {
        prefixInput = -1
        prefix = null
        var failure: Throwable? = null
        for (index in resources.indices.reversed()) {
            val resource = resources[index]
            resources[index] = null
            try {
                resource?.close()
            }
            catch (error: Throwable) {
                if (failure == null) failure = error
                else if (failure !== error) failure.addSuppressed(error)
            }
        }
        failure?.let { throw it }
    }
}
