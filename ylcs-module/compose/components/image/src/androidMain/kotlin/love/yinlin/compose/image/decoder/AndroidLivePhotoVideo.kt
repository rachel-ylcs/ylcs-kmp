package love.yinlin.compose.image.decoder

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import kotlin.math.ceil

internal actual fun openLivePhotoCover(bytes: ByteArray, options: ImageDecodeOptions): ImageDecoder =
    openPlatformImageDecoder(bytes, options)

internal actual suspend fun openLivePhotoVideo(bytes: ByteArray, options: ImageDecodeOptions, coverSize: IntSize?): LivePhotoVideo {
    val retriever = MediaMetadataRetriever()
    return throwClean({
        retriever.setDataSource(LivePhotoMediaSource(bytes))
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        require(width > 0 && height > 0 && width.toLong() * height <= 64L * 1024 * 1024)
        val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val source = if (rotation == 90 || rotation == 270) IntSize(height, width) else IntSize(width, height)
        AndroidLivePhotoVideo(retriever, duration, source, coverSize ?: options.sampledSize(source))
    }, retriever::release)
}

private class LivePhotoMediaSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize(): Long = bytes.size.toLong()

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        if (position < 0L || position >= bytes.size) return -1
        val start = position.toInt()
        val count = minOf(size, bytes.size - start)
        bytes.copyInto(buffer, offset, start, start + count)
        return count
    }

    override fun close() = Unit
}

private class AndroidLivePhotoVideo(
    private val retriever: MediaMetadataRetriever,
    override val durationMillis: Long,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
    private val source = originalSize
    private val scale = minOf(1.0, maxOf(size.width.toDouble() / source.width, size.height.toDouble() / source.height))
    // 当照片与视频宽高比不同时限制中间帧分配，随后裁剪到封面尺寸。
    private val decodeWidth = minOf(ceil(source.width * scale).toInt(), size.width.coerceAtMost(8192) * 2)
    private val decodeHeight = minOf(ceil(source.height * scale).toInt(), size.height.coerceAtMost(8192) * 2)

    override suspend fun frame(timeMillis: Long): ImageBitmap {
        val context = currentCoroutineContext()
        context.ensureActive()
        val timeMicros = timeMillis * 1000L
        val mode = MediaMetadataRetriever.OPTION_CLOSEST
        val bitmap = checkNotNull(if (Build.VERSION.SDK_INT >= 27) {
            retriever.getScaledFrameAtTime(timeMicros, mode, decodeWidth, decodeHeight)
        } else retriever.getFrameAtTime(timeMicros, mode)) { "Live Photo video frame is unavailable" }

        var output: Bitmap? = null
        var published = false
        return cleaning({
            val rendered = if (bitmap.width == size.width && bitmap.height == size.height) bitmap
            else Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also {
                output = it
                val factor = maxOf(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                val width = bitmap.width * factor
                val height = bitmap.height * factor
                val left = (size.width - width) / 2
                val top = (size.height - height) / 2
                Canvas(it).drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            context.ensureActive()
            rendered.prepareToDraw()
            rendered.asImageBitmap().also { published = true }
        }) {
            if (output != null || !published) bitmap.recycle()
            if (!published) output?.recycle()
        }
    }

    override fun close() = retriever.release()
}
