package love.yinlin.compose.image.animated

import androidx.compose.ui.unit.IntSize
import love.yinlin.exception.catchingNull
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames

internal actual val animatedRasterPlatform: AnimatedRasterPlatform? = object : AnimatedRasterPlatform {
    private fun target(size: ImageSize, raster: RasterDecodeContext): IntSize {
        require(size.pixels <= raster.maxDecodePixels) { "Animation exceeds the frame pixel budget" }
        val target = size.sampled(raster.targetSize, raster.scaleToFill, raster.maxDecodePixels)
        return IntSize(target.width, target.height)
    }

    override fun openGif(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames {
        val info = GifInfo(bytes)
        return AndroidGifDecoder(bytes, info, target(info.size, raster), animated = true)
    }

    override fun openWebp(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames {
        val info = WebpInfo(bytes)
        val target = target(info.size, raster)
        val native = if (info.frames.size > 1) catchingNull { AndroidSystemWebpDecoder(bytes, info, target) } else null
        return native ?: AndroidWebpDecoder(bytes, info, target, animated = true)
    }
}
