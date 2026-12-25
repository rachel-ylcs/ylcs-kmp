package love.yinlin.compose.image.decoder

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder as AndroidDecoder
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.IntSize
import java.nio.ByteBuffer
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.compose.image.data.PlatformImageAnimation
import love.yinlin.compose.image.data.AndroidPlatformImageAnimation
import love.yinlin.compose.image.core.AndroidRasterFrames
import love.yinlin.exception.catchingNull
import love.yinlin.exception.cleaning

internal actual val rasterPlatform: RasterPlatform = AndroidRasterPlatform

internal object AndroidRasterPlatform : RasterPlatform {
    override fun openEncoded(bytes: ByteArray, request: ImageDecodeOptions): RasterDecoder = decodeBitmap(bytes, request)

    private fun decodeBitmap(bytes: ByteArray, request: ImageDecodeOptions): RasterDecoder {
        var original = IntSize.Zero
        val source = AndroidDecoder.createSource(ByteBuffer.wrap(bytes))
        val bitmap = AndroidDecoder.decodeBitmap(source) { decoder, info, _ ->
            original = IntSize(info.size.width, info.size.height)
            val size = request.sampledSize(original)
            decoder.allocator = if (request.hardwareAllowed) AndroidDecoder.ALLOCATOR_HARDWARE else AndroidDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setTargetSize(size.width, size.height)
        }
        return AndroidBitmapDecoder(bitmap, original)
    }

    override fun takeAnimation(decoder: RasterDecoder): PlatformImageAnimation? = (decoder as? AndroidRasterFrames)?.takeDrawable()?.let(::AndroidPlatformImageAnimation)

    override fun openPixels(pixels: IntArray, size: IntSize, request: ImageDecodeOptions): RasterDecoder {
        val original = size
        val target = request.sampledSize(original)
        val bitmap = Bitmap.createBitmap(pixels, original.width, original.height, Bitmap.Config.ARGB_8888)
        if (target == original) return AndroidBitmapDecoder(bitmap, original)
        val scaled = cleaning({
            Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
        }, bitmap::recycle)
        return AndroidBitmapDecoder(scaled, original)
    }

    override fun allocationBytes(image: ImageBitmap): Long {
        val bitmap = image.asAndroidBitmap()
        check(!bitmap.isRecycled)

        val count = catchingNull { bitmap.allocationByteCount.toLong() }
        if (count != null) return count

        val colorSpace = when (bitmap.config) {
            Bitmap.Config.ALPHA_8 -> 1L
            Bitmap.Config.RGB_565, @Suppress("DEPRECATION") Bitmap.Config.ARGB_4444 -> 2L
            Bitmap.Config.RGBA_F16 -> 8L
            else -> 4L
        }
        return colorSpace * bitmap.width * bitmap.height
    }
}
