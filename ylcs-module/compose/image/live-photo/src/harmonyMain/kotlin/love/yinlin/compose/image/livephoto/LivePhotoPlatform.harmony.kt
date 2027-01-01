package love.yinlin.compose.image.livephoto

import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catching
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import kotlin.uuid.Uuid

internal actual object LivePhotoPlatform {
    private fun stageLivePhotoVideo(bytes: ByteArray, directory: File): File {
        directory.mkdirSync()
        val file = File(directory, "live-photo-${Uuid.random()}.mov")

        return throwClean({
            file.writeSync { it.write(bytes) }
            file
        }) {
            catching(file::deleteSync)
        }
    }

    actual fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = raster.openFrames(bytes)

    actual suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo? {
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
                    }) {
                        HarmonyLivePhotoBridge.close(handle)
                    }
                }) {
                    catching(file::deleteSync)
                }
            }
        }) {
            opened?.close()
        }
    }
}
