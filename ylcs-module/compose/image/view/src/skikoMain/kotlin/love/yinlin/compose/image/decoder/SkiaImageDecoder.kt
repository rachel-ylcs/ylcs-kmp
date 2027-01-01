package love.yinlin.compose.image.decoder

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.exception.cleaning
import org.jetbrains.skia.*
import kotlin.coroutines.CoroutineContext

@Stable
internal class SkiaImageDecoder(
    private val data: Data?,
    private val codec: Codec?,
    private val staticImage: Image?,
    override val originalSize: IntSize,
    override val size: IntSize,
    animated: Boolean,
    private val origin: EncodedOrigin = EncodedOrigin.TOP_LEFT,
    private val sampling: SamplingMode = SamplingMode.LINEAR,
) : RasterFrames {
    private val frames: Array<AnimationFrameInfo> = if (animated) requireNotNull(codec).framesInfo else []
    override val durations: IntArray = if (animated) IntArray(frames.size) { RasterFrames.normalizedDuration(frames[it].duration) } else [0]
    override val repeatCount: Int = if (animated) requireNotNull(codec).repetitionCount else 0

    private var scratch: Bitmap? = null
    private var lastFrame = -1
    private val frameSize = if (codec?.encodedImageFormat == EncodedImageFormat.WEBP) size else originalSize

    override suspend fun firstFrame(): ImageBitmap {
        if (staticImage != null || frameSize != size) return frame(0)

        val context = currentCoroutineContext()
        context.ensureActive()
        val bitmap = Bitmap()
        var transferred = false
        return cleaning({
            check(bitmap.allocPixels(ImageInfo.makeN32Premul(size.width, size.height)))
            requireNotNull(codec).readPixels(bitmap, 0, -1)
            context.ensureActive()
            bitmap.setImmutable()
            bitmap.asComposeImageBitmap().also { transferred = true }
        }) {
            if (!transferred) bitmap.close()
        }
    }

    override suspend fun frame(index: Int): ImageBitmap {
        require(index in durations.indices)
        val context = currentCoroutineContext()
        context.ensureActive()
        if (staticImage != null) return render(staticImage, context)

        val bitmap = scratch ?: Bitmap().also {
            scratch = it
            check(it.allocPixels(ImageInfo.makeN32Premul(frameSize.width, frameSize.height)))
        }
        val required = frames[index].requiredFrame
        val prior = if (lastFrame in 0 ..< index && required >= 0 && lastFrame >= required && frames[lastFrame].disposalMethod != AnimationDisposalMode.RESTORE_PREVIOUS) lastFrame else -1

        // 增量解码
        requireNotNull(codec).readPixels(bitmap, index, prior)
        context.ensureActive()
        lastFrame = index

        return bitmap.copyImageBitmap(size, context, sampling)
    }

    private fun render(image: Image, context: CoroutineContext): ImageBitmap {
        val bitmap = Bitmap()
        var transferred = false

        return cleaning({
            check(bitmap.allocPixels(ImageInfo.makeN32Premul(size.width, size.height)))

            val canvas = Canvas(bitmap)
            cleaning({
                canvas.clear(0)
                val source = Rect.makeWH(image.width.toFloat(), image.height.toFloat())

                if (origin == EncodedOrigin.TOP_LEFT) {
                    canvas.drawImageRect(image, source, Rect.makeWH(size.width.toFloat(), size.height.toFloat()), sampling, null, true)
                }
                else {
                    val rotated = origin.swapsWidthHeight()
                    val width = if (rotated) image.height else image.width
                    val height = if (rotated) image.width else image.height

                    canvas.scale(size.width.toFloat() / width, size.height.toFloat() / height)
                    canvas.concat(origin.toMatrix(width, height))
                    canvas.drawImageRect(image, source, source, sampling, null, true)
                }
            }, canvas::close)

            context.ensureActive()
            bitmap.setImmutable()
            val imageBitmap = bitmap.asComposeImageBitmap()
            transferred = true
            imageBitmap
        }) {
            if (!transferred) bitmap.close()
        }
    }

    override fun close() {
        scratch?.close()
        staticImage?.close()
        codec?.close()
        data?.close()
    }
}
