package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.concurrent.Lock
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catching
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import org.jetbrains.skia.*
import org.jetbrains.skia.impl.use

internal class HarmonyLivePhotoVideo(
    private var handle: Long,
    private val file: File,
    override val durationMillis: Long,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
    companion {
        internal suspend fun renderLivePhotoFrame(image: Image, target: IntSize): ImageBitmap {
            val context = currentCoroutineContext()
            context.ensureActive()

            val bitmap = if (image.width == target.width && image.height == target.height) Bitmap.makeFromImage(image)
            else {
                Bitmap().apply {
                    throwClean({
                        check(allocPixels(ImageInfo.makeN32Premul(target.width, target.height)))

                        val scale = maxOf(target.width.toFloat() / image.width, target.height.toFloat() / image.height)
                        val width = image.width * scale
                        val height = image.height * scale

                        Canvas(this).use { canvas ->
                            canvas.drawImageRect(
                                image = image,
                                src = Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                                dst = Rect.makeXYWH((target.width - width) / 2, (target.height - height) / 2, width, height),
                                samplingMode = SamplingMode.LINEAR,
                                paint = null,
                                strict = false
                            )
                        }
                    }, ::close)
                }
            }

            return throwClean({
                context.ensureActive()
                bitmap.setImmutable()
                bitmap.asComposeImageBitmap()
            }, bitmap::close)
        }
    }

    private val lock = Lock()
    private val info = ImageInfo(originalSize.width, originalSize.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)

    override suspend fun frame(timeMillis: Long): ImageBitmap = Coroutines.io {
        val bytes = originalSize.width * originalSize.height * 4

        Data.makeUninitialized(bytes).use { pixels ->
            lock.synchronized {
                check(handle != 0L && HarmonyLivePhotoBridge.read(handle, timeMillis, pixels.writableData(), bytes)) {
                    "Cannot read the Live Photo video frame"
                }
            }

            Image.makeRaster(info, pixels, originalSize.width * 4).use {
                renderLivePhotoFrame(it, size)
            }
        }
    }

    override fun close() = lock.synchronized {
        val current = handle
        if (current != 0L) {
            handle = 0
            cleaning({
                HarmonyLivePhotoBridge.close(current)
            }) {
                catching(file::deleteSync)
            }
        }
    }
}
