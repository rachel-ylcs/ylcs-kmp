@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import org.jetbrains.skia.*
import org.jetbrains.skia.impl.use
import platform.AVFoundation.*
import platform.CoreGraphics.*
import platform.CoreMedia.*
import platform.Foundation.*

internal class IOSLivePhotoVideo(
    private val generator: AVAssetImageGenerator,
    private val url: NSURL,
    override val durationMillis: Long,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
    companion {
        internal inline fun renderLivePhotoBitmap(size: IntSize, draw: (CGContextRef) -> Unit): Bitmap {
            val rowBytes = size.width * 4
            val bytes = rowBytes.toLong() * size.height
            require(bytes in 1L .. Int.MAX_VALUE.toLong())

            val pixels = ByteArray(bytes.toInt())
            pixels.usePinned { pinned ->
                val colors = checkNotNull(CGColorSpaceCreateWithName(kCGColorSpaceSRGB))
                cleaning({
                    val context = checkNotNull(CGBitmapContextCreate(
                        pinned.addressOf(0), size.width.toULong(), size.height.toULong(), 8UL, rowBytes.toULong(),
                        colors, CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big,
                    ))
                    cleaning({ draw(context) }) { CGContextRelease(context) }
                }) { CGColorSpaceRelease(colors) }
            }

            val info = ImageInfo(size.width, size.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB)

            return Data.makeFromBytes(pixels).use { data ->
                Image.makeRaster(info, data, rowBytes).use {
                    Bitmap.makeFromImage(it).apply { setImmutable() }
                }
            }
        }
    }

    override suspend fun frame(timeMillis: Long): ImageBitmap {
        val context = currentCoroutineContext()
        context.ensureActive()

        return autoreleasepool {
            val image = checkNotNull(generator.copyCGImageAtTime(CMTimeMake(timeMillis, 1000), actualTime = null, error = null))
            val bitmap = cleaning({
                val width = CGImageGetWidth(image).toDouble()
                val height = CGImageGetHeight(image).toDouble()
                val scale = maxOf(size.width / width, size.height / height)
                val scaledWidth = width * scale
                val scaledHeight = height * scale

                renderLivePhotoBitmap(size) { bitmapContext ->
                    CGContextDrawImage(bitmapContext, CGRectMake((size.width - scaledWidth) / 2, (size.height - scaledHeight) / 2, scaledWidth, scaledHeight), image)
                }
            }) {
                CGImageRelease(image)
            }

            throwClean({
                context.ensureActive()
                bitmap.asComposeImageBitmap()
            }, bitmap::close)
        }
    }

    override fun close() {
        generator.cancelAllCGImageGeneration()
        NSFileManager.defaultManager.removeItemAtURL(url, error = null)
    }
}
