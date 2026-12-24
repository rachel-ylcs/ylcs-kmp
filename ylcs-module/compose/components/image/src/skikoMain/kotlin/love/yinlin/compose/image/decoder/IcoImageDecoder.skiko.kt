package love.yinlin.compose.image.decoder

import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.impl.use

internal actual fun openIcoPixels(pixels: IntArray, original: IntSize, options: ImageDecodeOptions): ImageDecoder {
    val target = options.sampledSize(original)
    val bgra = ByteArray(pixels.size * 4)
    for (index in pixels.indices) {
        val value = pixels[index]
        val offset = index * 4
        bgra[offset] = value.toByte()
        bgra[offset + 1] = (value ushr 8).toByte()
        bgra[offset + 2] = (value ushr 16).toByte()
        bgra[offset + 3] = (value ushr 24).toByte()
    }
    val info = ImageInfo(original.width, original.height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL, ColorSpace.sRGB)
    val bitmap = Data.makeFromBytes(bgra).use { data ->
        Image.makeRaster(info, data, original.width * 4).use(Bitmap::makeFromImage)
    }
    bitmap.setImmutable()
    return SkiaBitmapDecoder(bitmap, original, target, options.samplingMode)
}
