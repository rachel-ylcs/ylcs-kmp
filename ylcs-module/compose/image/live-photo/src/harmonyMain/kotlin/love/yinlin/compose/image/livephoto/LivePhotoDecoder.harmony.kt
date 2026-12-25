package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.exception.catching
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import love.yinlin.media.HarmonyVideoFrameReader
import org.jetbrains.skia.impl.use

internal actual val livePhotoPlatform: LivePhotoPlatform = object : LivePhotoPlatform {
    override suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo {
        val file = stageLivePhotoVideo(bytes, checkNotNull(directory))
        return throwClean({
            val reader = HarmonyVideoFrameReader.open(file.path)
            throwClean({
                val sampled = sampleSize(reader.originalSize)
                HarmonyLivePhotoVideo(reader, file, coverSize ?: sampled)
            }, reader::close)
        }) { catching(file::deleteSync) }
    }
}

private class HarmonyLivePhotoVideo(
    private val reader: HarmonyVideoFrameReader,
    private val file: File,
    override val size: IntSize,
) : LivePhotoVideo {
    override val durationMillis: Long get() = reader.durationMillis
    override val originalSize: IntSize get() = reader.originalSize

    override suspend fun frame(timeMillis: Long): ImageBitmap =
        reader.frame(timeMillis).use { renderLivePhotoFrame(it, size) }

    override fun close() = cleaning(reader::close) { catching(file::deleteSync) }
}
