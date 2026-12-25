@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
package love.yinlin.compose.image.livephoto

import love.yinlin.foundation.fs.File
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.io.toNSData
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.compose.image.core.ImageSize
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.impl.use
import platform.AVFoundation.*
import platform.CoreGraphics.*
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.Foundation.*
import platform.UIKit.*

internal actual val livePhotoPlatform: LivePhotoPlatform = object : LivePhotoPlatform {
    override fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames = autoreleasepool {
        val photo = UIImage(data = bytes.toNSData())
        val original = photo.size.useContents { IntSize(width.toInt(), height.toInt()) }
        val sampled = ImageSize(original.width, original.height).sampled(raster.targetSize, raster.scaleToFill, raster.maxDecodePixels)
        val target = IntSize(sampled.width, sampled.height)
        val rendered = renderLivePhotoBitmap(target) { context ->
            CGContextTranslateCTM(context, 0.0, target.height.toDouble())
            CGContextScaleCTM(context, 1.0, -1.0)
            UIGraphicsPushContext(context)
            cleaning({
                photo.drawInRect(CGRectMake(0.0, 0.0, target.width.toDouble(), target.height.toDouble()))
            }, ::UIGraphicsPopContext)
        }
        val image = rendered.asComposeImageBitmap()
        object : RasterFrames {
            override val originalSize = original
            override val size = target
            override val durations = intArrayOf(0)
            override val repeatCount = 0
            override suspend fun frame(index: Int): ImageBitmap {
                require(index == 0)
                return image
            }
            override fun close() {}
        }
    }

    override suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo = autoreleasepool {
        val path = "${NSTemporaryDirectory()}rachel-live-photo-${NSUUID().UUIDString}.mov"
        val url = NSURL.fileURLWithPath(path)
        val manager = NSFileManager.defaultManager
        throwClean({
            check(bytes.toNSData().writeToURL(url, atomically = false))
            val asset = AVURLAsset.URLAssetWithURL(url, options = null)
            val seconds = CMTimeGetSeconds(asset.duration)
            require(seconds.isFinite() && seconds > 0.0)
            val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack
            checkNotNull(track) { "Live Photo video track is unavailable" }
            val original = CGSizeApplyAffineTransform(track.naturalSize, track.preferredTransform).useContents {
                IntSize(kotlin.math.abs(width).toInt(), kotlin.math.abs(height).toInt())
            }
            val sampled = sampleSize(original)
            val size = coverSize ?: sampled
            val generator = AVAssetImageGenerator(asset).apply {
                appliesPreferredTrackTransform = true
                maximumSize = CGSizeMake(minOf(size.width * 2.0, 16384.0), minOf(size.height * 2.0, 16384.0))
                requestedTimeToleranceBefore = CMTimeMake(33L, 1000)
                requestedTimeToleranceAfter = CMTimeMake(33L, 1000)
            }
            IOSLivePhotoVideo(generator, url, (seconds * 1000).toLong(), original, size)
        }) {
            manager.removeItemAtURL(url, error = null)
        }
    }
}

private class IOSLivePhotoVideo(
    private val generator: AVAssetImageGenerator,
    private val url: NSURL,
    override val durationMillis: Long,
    override val originalSize: IntSize,
    override val size: IntSize,
) : LivePhotoVideo {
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
            }) { CGImageRelease(image) }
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

private inline fun renderLivePhotoBitmap(size: IntSize, draw: (CGContextRef) -> Unit): Bitmap {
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
        Image.makeRaster(info, data, rowBytes).use { Bitmap.makeFromImage(it).apply { setImmutable() } }
    }
}
