package love.yinlin.compose.image.decoder

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.compose.image.data.PlatformImageAnimation

internal interface RasterPlatform {
    fun openEncoded(bytes: ByteArray, request: ImageDecodeOptions): RasterDecoder
    fun openPixels(pixels: IntArray, size: IntSize, request: ImageDecodeOptions): RasterDecoder
    fun allocationBytes(image: ImageBitmap): Long
    fun takeAnimation(decoder: RasterDecoder): PlatformImageAnimation? = null
}

internal expect val rasterPlatform: RasterPlatform
