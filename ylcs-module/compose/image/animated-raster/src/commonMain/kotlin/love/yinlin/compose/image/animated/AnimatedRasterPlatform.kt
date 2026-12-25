package love.yinlin.compose.image.animated

import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames

internal interface AnimatedRasterPlatform {
    fun openGif(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames
    fun openWebp(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames
}

internal expect val animatedRasterPlatform: AnimatedRasterPlatform?
