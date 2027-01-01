package love.yinlin.compose.image.livephoto

import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import love.yinlin.web.binary.binaryBlob
import love.yinlin.web.browser.Browser
import love.yinlin.web.dom.createElement
import org.khronos.webgl.toInt8Array
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.url.URL

internal actual object LivePhotoPlatform {
    actual fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = raster.openFrames(bytes)

    actual suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo? {
        check(Browser.document != null) { "Live Photo video requires a browser" }

        val element = createElement<HTMLVideoElement>().apply {
            muted = true
            autoplay = false
            preload = "auto"
            setAttribute("playsinline", "")
        }
        val url = URL.createObjectURL(binaryBlob(bytes.toInt8Array(), "video/mp4"))

        return throwClean({
            element.src = url
            element.load()
            WebLivePhotoVideo.awaitFrame(element)
            val original = IntSize(element.videoWidth, element.videoHeight)
            val sampled = sampleSize(original)
            WebLivePhotoVideo(element, url, original, coverSize ?: sampled)
        }) {
            WebLivePhotoVideo.releaseVideo(element, url)
        }
    }
}
