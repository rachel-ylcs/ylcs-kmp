package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize

@Stable
interface RasterFrames : AutoCloseable {
    val originalSize: IntSize
    val size: IntSize
    val durations: IntArray
    val repeatCount: Int

    suspend fun firstFrame(): ImageBitmap = frame(0)
    suspend fun frame(index: Int): ImageBitmap

    companion {
        fun normalizedDuration(milliseconds: Int): Int = if (milliseconds < 20) 100 else milliseconds
    }
}
