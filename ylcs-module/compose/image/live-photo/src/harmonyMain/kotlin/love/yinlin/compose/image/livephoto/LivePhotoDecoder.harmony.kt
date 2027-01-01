package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.concurrent.Lock
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catching
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.impl.use

internal actual val livePhotoPlatform: LivePhotoPlatform = object : LivePhotoPlatform {
    override suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo {
        var opened: HarmonyLivePhotoVideo? = null
        return throwClean({
            Coroutines.io {
                val file = stageLivePhotoVideo(bytes, checkNotNull(directory))
                throwClean({
                    val info = LongArray(3)
                    val handle = HarmonyLivePhotoBridge.open(file.path, info)
                    check(handle != 0L) { "Cannot open the Live Photo video" }
                    throwClean({
                        val original = IntSize(info[0].toInt(), info[1].toInt())
                        val sampled = sampleSize(original)
                        HarmonyLivePhotoVideo(handle, file, info[2], original, coverSize ?: sampled).also { opened = it }
                    }) { HarmonyLivePhotoBridge.close(handle) }
                }) { catching(file::deleteSync) }
            }
        }) { opened?.close() }
    }
}

private class HarmonyLivePhotoVideo(
    private var handle: Long,
    private val file: File,
    override val durationMillis: Long,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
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
            Image.makeRaster(info, pixels, originalSize.width * 4).use { renderLivePhotoFrame(it, size) }
        }
    }

    override fun close() = lock.synchronized {
        val current = handle
        if (current != 0L) {
            handle = 0
            cleaning({ HarmonyLivePhotoBridge.close(current) }) { catching(file::deleteSync) }
        }
    }
}
