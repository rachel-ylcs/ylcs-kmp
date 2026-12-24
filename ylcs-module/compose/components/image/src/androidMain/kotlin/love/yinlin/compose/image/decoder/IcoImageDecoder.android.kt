package love.yinlin.compose.image.decoder

import android.graphics.Bitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions
import love.yinlin.exception.cleaning

internal actual fun openIcoPixels(pixels: IntArray, original: IntSize, options: ImageDecodeOptions): ImageDecoder {
    val target = options.sampledSize(original)
    val bitmap = Bitmap.createBitmap(pixels, original.width, original.height, Bitmap.Config.ARGB_8888)
    if (target == original) return AndroidBitmapDecoder(bitmap, original)
    val scaled = cleaning({
        Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
    }, bitmap::recycle)
    return AndroidBitmapDecoder(scaled, original)
}
