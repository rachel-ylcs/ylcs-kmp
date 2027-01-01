package love.yinlin.compose.image.decoder

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.compose.image.data.PlatformImageAnimation

internal expect object RasterPlatform {
    fun openEncoded(bytes: ByteArray, request: ImageDecodeOptions): RasterFrames
    fun openPixels(pixels: IntArray, size: IntSize, request: ImageDecodeOptions): RasterFrames
    fun allocationBytes(image: ImageBitmap): Long
    fun takeAnimation(decoder: RasterFrames): PlatformImageAnimation?
}
