@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.compose.image.livephoto

import love.yinlin.foundation.fs.File
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.throwClean
import love.yinlin.lang.asByteArray
import love.yinlin.web.dom.createElement
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.impl.use
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toInt8Array
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import kotlin.time.Duration.Companion.seconds

private fun browserVideoAvailable(): Boolean = js("typeof document !== 'undefined'")
private fun livePhotoBlob(bytes: Int8Array): Blob = js("new Blob([bytes], {type: 'video/mp4'})")

internal actual val livePhotoPlatform: LivePhotoPlatform = object : LivePhotoPlatform {
    override suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo {
        check(browserVideoAvailable()) { "Live Photo video requires a browser" }
        val element = createElement<HTMLVideoElement>().apply {
            muted = true
            autoplay = false
            preload = "auto"
            setAttribute("playsinline", "")
        }
        val url = URL.createObjectURL(livePhotoBlob(bytes.toInt8Array()))
        return throwClean({
            element.src = url
            element.load()
            element.awaitFrame()
            val original = IntSize(element.videoWidth, element.videoHeight)
            val sampled = sampleSize(original)
            WebLivePhotoVideo(element, url, original, coverSize ?: sampled)
        }) { element.releaseVideo(url) }
    }
}

private suspend fun HTMLVideoElement.awaitFrame() {
    val ready = Coroutines.timeoutOrNull(3.seconds) {
        while (readyState < 2 || seeking) {
            check(error == null) { "Browser cannot decode the Live Photo clip" }
            delay(8L)
        }
        true
    }
    check(ready == true) { "Timed out decoding a browser video frame" }
}

private fun HTMLVideoElement.releaseVideo(url: String) {
    pause()
    removeAttribute("src")
    load()
    URL.revokeObjectURL(url)
}

private class WebLivePhotoVideo(
    private val element: HTMLVideoElement,
    private val url: String,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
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
        element.awaitFrame()
        val scale = minOf(originalSize.width.toDouble() / size.width, originalSize.height.toDouble() / size.height)
        val width = size.width * scale
        val height = size.height * scale
        context.drawImage(element, (originalSize.width - width) / 2, (originalSize.height - height) / 2,
            width, height, 0.0, 0.0, size.width.toDouble(), size.height.toDouble())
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
        element.releaseVideo(url)
    }
}
