@file:Suppress("UnusedReceiverParameter")
package love.yinlin.compose.graphics

import androidx.compose.ui.graphics.ImageBitmap
import love.yinlin.compose.graphics.CropRegion
import love.yinlin.compose.graphics.ImageFormat
import love.yinlin.compose.graphics.ImageQuality

// ByteArray <-> ImageBitmap

internal expect fun decodeImageBitmap(data: ByteArray): ImageBitmap?
companion fun ImageBitmap.decode(data: ByteArray): ImageBitmap? = decodeImageBitmap(data)
expect fun ImageBitmap.encode(format: ImageFormat = ImageFormat.WEBP, quality: ImageQuality = ImageQuality.Full): ByteArray?

// Image process

expect class PlatformImage {
    val width: Int
    val height: Int
    val hasAlpha: Boolean
}

internal expect fun decodePlatformImage(data: ByteArray): PlatformImage?
companion fun PlatformImage.decode(data: ByteArray): PlatformImage? = decodePlatformImage(data)
expect fun PlatformImage.encode(format: ImageFormat = ImageFormat.WEBP, quality: ImageQuality = ImageQuality.Full): ByteArray?
expect fun PlatformImage.detachImageBitmap(): ImageBitmap
expect fun PlatformImage.copy(): PlatformImage?
expect fun PlatformImage.crop(rect: CropRegion)

internal fun calculateThumbnailScale(width: Int, height: Int, longImageThreshold: Float, maxSizeNormal: Int, minSizeLong: Int): Triple<Int, Int, Boolean> {
    val aspectRatio = width / height.toFloat()
    val minSize = minOf(width, height)
    val maxSize = maxOf(width, height)
    return if (aspectRatio < 1 / longImageThreshold || aspectRatio > longImageThreshold) { // 长图
        if (maxSize > minSizeLong) { // 需要缩放
            val scale = maxSize / minSizeLong.toFloat()
            Triple((width / scale).toInt(), (height / scale).toInt(), true)
        }
        else Triple(width, height, false)
    }
    else { // 普通图
        if (minSize > maxSizeNormal) {
            val scale = minSize / maxSizeNormal.toFloat()
            Triple((width / scale).toInt(), (height / scale).toInt(), true)
        }
        else Triple(width, height, false)
    }
}

expect fun PlatformImage.thumbnail(longImageThreshold: Float = 3.33333f, maxSizeNormal: Int = 1080, minSizeLong: Int = 3000)
