package love.yinlin.compose.image.decoder

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.exception.catching
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import love.yinlin.media.HarmonyVideoFrameReader
import org.jetbrains.skia.impl.use

internal actual fun openLivePhotoCover(bytes: ByteArray, options: ImageDecodeOptions): ImageDecoder =
    openPlatformImageDecoder(bytes, options)

internal actual suspend fun openLivePhotoVideo(bytes: ByteArray, options: ImageDecodeOptions, coverSize: IntSize?): LivePhotoVideo {
    val file = stageLivePhotoVideo(bytes)
    return throwClean({
        val reader = HarmonyVideoFrameReader.open(file.path)
        throwClean({
            val sampled = options.sampledSize(reader.originalSize)
            HarmonyLivePhotoVideo(reader, file, coverSize ?: sampled)
        }, reader::close)
    }) { catching(file::deleteSync) }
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
