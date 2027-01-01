package love.yinlin.compose.image.livephoto

import android.media.MediaMetadataRetriever
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File

internal actual object LivePhotoPlatform {
    actual fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = raster.openFrames(bytes)

    actual suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo? {
        val retriever = MediaMetadataRetriever()

        return throwClean({
            retriever.setDataSource(LivePhotoMediaSource(bytes))
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            require(width > 0 && height > 0 && width.toLong() * height <= 64L * 1024 * 1024)

            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val source = if (rotation == 90 || rotation == 270) IntSize(height, width) else IntSize(width, height)
            AndroidLivePhotoVideo(retriever, duration, source, coverSize ?: sampleSize(source))
        }, retriever::release)
    }
}
