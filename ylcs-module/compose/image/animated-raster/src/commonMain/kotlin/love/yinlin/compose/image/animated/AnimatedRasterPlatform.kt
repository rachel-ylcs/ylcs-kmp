package love.yinlin.compose.image.animated

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames

@Stable
internal expect class AnimatedRasterPlatform() {
    val supported: Boolean
    fun openGif(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames
    fun openWebp(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames
}
