package love.yinlin.compose.image.livephoto

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterFrames

@Stable
class IOSLivePhotoFrames(original: IntSize, target: IntSize, private val image: ImageBitmap) : RasterFrames {
    override val originalSize = original

    override val size = target

    override val durations: IntArray = [0]

    override val repeatCount = 0

    override suspend fun frame(index: Int): ImageBitmap {
        require(index == 0)
        return image
    }

    override fun close() { }
}
