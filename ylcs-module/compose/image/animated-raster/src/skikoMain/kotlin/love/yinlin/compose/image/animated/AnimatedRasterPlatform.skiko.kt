package love.yinlin.compose.image.animated

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.platform.unsupportedPlatform

@Stable
internal actual class AnimatedRasterPlatform {
    actual val supported: Boolean = false

    actual fun openGif(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = unsupportedPlatform()

    actual fun openWebp(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = unsupportedPlatform()
}
