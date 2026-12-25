package love.yinlin.compose.image.animated

import android.graphics.Bitmap
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.exception.cleaning
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale

@Stable
internal class AndroidGifDecoder(
    bytes: ByteArray,
    info: GifInfo,
    target: IntSize,
    animated: Boolean,
) : RasterFrames {
    private val frames = GifFrames(bytes, info)
    override val originalSize: IntSize = IntSize(info.size.width, info.size.height)
    override val size: IntSize = target
    override val durations: IntArray = if (animated) info.durations else [info.durations[0]]
    override val repeatCount: Int = info.repeatCount
    private val bitmap = createBitmap(originalSize.width, originalSize.height)

    override suspend fun frame(index: Int): ImageBitmap {
        require(index in durations.indices)
        val context = currentCoroutineContext()
        val pixels = frames.frame(index, context)
        context.ensureActive()
        bitmap.setPixels(pixels, 0, originalSize.width, 0, 0, originalSize.width, originalSize.height)
        context.ensureActive()

        val scaled = if (size == originalSize) requireNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false)) else bitmap.scale(size.width, size.height)
        var transferred = false
        return cleaning({
            context.ensureActive()
            scaled.prepareToDraw()
            scaled.asImageBitmap().also { transferred = true }
        }) {
            if (!transferred) scaled.recycle()
        }
    }

    override fun close() = bitmap.recycle()
}
