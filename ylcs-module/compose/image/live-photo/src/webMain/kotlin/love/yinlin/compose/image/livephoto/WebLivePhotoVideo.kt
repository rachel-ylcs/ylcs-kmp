package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import love.yinlin.coroutines.Coroutines
import love.yinlin.lang.asByteArray
import love.yinlin.web.dom.createElement
import org.jetbrains.skia.*
import org.jetbrains.skia.impl.use
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.url.URL
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalWasmJsInterop::class)
internal class WebLivePhotoVideo(
    private val element: HTMLVideoElement,
    private val url: String,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
    companion {
        internal suspend fun awaitFrame(element: HTMLVideoElement) {
            val ready = Coroutines.timeoutOrNull(3.seconds) {
                while (element.readyState < 2 || element.seeking) {
                    check(element.error == null) { "Browser cannot decode the Live Photo clip" }
                    delay(8L.milliseconds)
                }
                true
            }

            check(ready == true) { "Timed out decoding a browser video frame" }
        }

        internal fun releaseVideo(element: HTMLVideoElement, url: String) {
            element.pause()
            element.removeAttribute("src")
            element.load()
            URL.revokeObjectURL(url)
        }
    }

    override val durationMillis: Long = (element.duration * 1000).toLong()

    private val canvas = createElement<HTMLCanvasElement>().apply {
        width = size.width
        height = size.height
    }

    private val context = canvas.getContext("2d") as CanvasRenderingContext2D

    private val info = ImageInfo(size.width, size.height, ColorType.RGBA_8888, ColorAlphaType.OPAQUE, ColorSpace.sRGB)

    override suspend fun frame(timeMillis: Long): ImageBitmap {
        val time = timeMillis / 1000.0
        if (element.currentTime != time) element.currentTime = time
        awaitFrame(element)

        val scale = minOf(originalSize.width.toDouble() / size.width, originalSize.height.toDouble() / size.height)
        val width = size.width * scale
        val height = size.height * scale
        context.drawImage(element, (originalSize.width - width) / 2, (originalSize.height - height) / 2, width, height, 0.0, 0.0, size.width.toDouble(), size.height.toDouble())
        val pixels = context.getImageData(0.0, 0.0, size.width.toDouble(), size.height.toDouble()).data.buffer.asByteArray

        return Data.makeFromBytes(pixels).use { data ->
            Image.makeRaster(info, data, size.width * 4).use { image ->
                Bitmap.makeFromImage(image).apply { setImmutable() }.asComposeImageBitmap()
            }
        }
    }

    override fun close() {
        canvas.width = 0
        canvas.height = 0
        releaseVideo(element, url)
    }
}
