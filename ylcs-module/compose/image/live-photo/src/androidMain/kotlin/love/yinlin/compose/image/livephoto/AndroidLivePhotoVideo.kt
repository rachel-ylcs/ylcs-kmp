package love.yinlin.compose.image.livephoto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.exception.cleaning
import kotlin.math.ceil
import androidx.core.graphics.createBitmap

internal class AndroidLivePhotoVideo(
    private val retriever: MediaMetadataRetriever,
    override val durationMillis: Long,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
    private val source = originalSize
    private val scale = minOf(1.0, maxOf(size.width.toDouble() / source.width, size.height.toDouble() / source.height))

    // 当照片与视频宽高比不同时限制中间帧分配，随后裁剪到封面尺寸
    private val decodeWidth = minOf(ceil(source.width * scale).toInt(), size.width.coerceAtMost(8192) * 2)
    private val decodeHeight = minOf(ceil(source.height * scale).toInt(), size.height.coerceAtMost(8192) * 2)

    override suspend fun frame(timeMillis: Long): ImageBitmap {
        val context = currentCoroutineContext()
        context.ensureActive()

        val timeMicros = timeMillis * 1000L
        val mode = MediaMetadataRetriever.OPTION_CLOSEST
        val bitmap = checkNotNull(retriever.getScaledFrameAtTime(timeMicros, mode, decodeWidth, decodeHeight)) {
            "Live Photo video frame is unavailable"
        }

        var output: Bitmap? = null
        var published = false

        return cleaning({
            val rendered = if (bitmap.width == size.width && bitmap.height == size.height) bitmap else {
                createBitmap(size.width, size.height).also {
                    output = it
                    val factor = maxOf(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                    val width = bitmap.width * factor
                    val height = bitmap.height * factor
                    val left = (size.width - width) / 2
                    val top = (size.height - height) / 2

                    Canvas(it).drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG))
                }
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
