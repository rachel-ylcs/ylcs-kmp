package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize

interface LivePhotoVideo : AutoCloseable {
    val durationMillis: Long
    val originalSize: IntSize
    val size: IntSize
    suspend fun frame(timeMillis: Long): ImageBitmap
}
