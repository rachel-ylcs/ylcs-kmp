package love.yinlin.compose.image

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.compose.image.decoder.*
import love.yinlin.compose.image.input.*
import love.yinlin.exception.catchingError
import kotlin.reflect.KClass

@Stable
internal class ImageComponents(customInputs: List<ImageInput<*>>, customFormats: List<ImageFormat>) {
    val platformFilesAllowed: Boolean = customFormats.isEmpty() && supportsPlatformImageFiles
    private val inputs: Map<KClass<out ImageSource>, ImageInput<*>>
    private val formats: List<ImageFormat>

    init {
        val builtInInputs: List<ImageInput<*>> = [
            WebImageInput, LocalFileImageInput, ResourceFileImageInput, ByteArrayImageInput, LivePhotoImageInput, LivePhotoNetworkInput,
        ]
        val builtInFormats: List<ImageFormat> = [
            IcoImageFormat, JpegImageFormat, PngImageFormat, BmpImageFormat, GifImageFormat, WebpImageFormat,
        ]
        inputs = (builtInInputs + customInputs).associateBy { it.sourceClass }
        formats = (builtInFormats + customFormats).asReversed()
    }

    @Suppress("UNCHECKED_CAST")
    fun input(source: ImageSource): ImageInput<ImageSource> = checkNotNull(inputs[source::class]) { "Image input is not configured for this source type" } as ImageInput<ImageSource>

    suspend fun open(bytes: ByteArray, options: ImageDecodeOptions): ImageDecoder {
        val format = formats.firstOrNull { it.matches(bytes) }
        if (format === JpegImageFormat && options.animated) {
            findEmbeddedMotionPhoto(bytes)?.let { return openEmbeddedMotionPhoto(bytes, it, options) }
        }
        if (format == null) {
            if (isHeifCover(bytes)) {
                findEmbeddedMotionPhoto(bytes)?.let { return openEmbeddedMotionPhoto(bytes, it, options) }
                return openLivePhotoCover(bytes, options.staticOptions())
            }
            if (bytes.matchesImageSignature(0, "PK\u0003\u0004")) {
                val pair = readLivePhotoArchive(bytes, ImageManager.configuration.maxSourceBytes)
                return openLivePhoto(pair.photo, pair.video, options)
            }
            error("Image format is not configured")
        }
        // 无关格式注册不影响内置 WebP；自定义逐帧实现仍保留完整控制权
        options.platformAnimationAllowed = format === WebpImageFormat
        return format.open(bytes, options)
    }

    private suspend fun openEmbeddedMotionPhoto(bytes: ByteArray, motion: EmbeddedMotionPhoto, options: ImageDecodeOptions): ImageDecoder =
        openLivePhoto(bytes.copyOf(motion.photoEnd), bytes.copyOfRange(motion.videoStart, motion.videoEnd), options)

    suspend fun openLivePhoto(photo: ByteArray, video: ByteArray, options: ImageDecodeOptions): ImageDecoder {
        val staticOptions = options.staticOptions()
        var cover: ImageDecoder? = null
        val error = catchingError {
            cover = formats.firstOrNull { it.matches(photo) }?.open(photo, staticOptions) ?: openLivePhotoCover(photo, staticOptions)
        }
        if (error != null && (error is Error || !isHeifCover(photo))) throw error
        return LivePhotoDecoder.open(cover, video, options) ?: throw checkNotNull(error)
    }
}
