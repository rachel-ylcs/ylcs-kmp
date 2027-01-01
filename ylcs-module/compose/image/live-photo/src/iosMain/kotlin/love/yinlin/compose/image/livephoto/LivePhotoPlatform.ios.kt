package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.RasterDecodeContext
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import love.yinlin.io.toNSData
import platform.AVFoundation.*
import platform.CoreGraphics.*
import platform.CoreMedia.*
import platform.Foundation.*
import platform.UIKit.*
import kotlin.math.abs

@OptIn(ExperimentalForeignApi::class)
internal actual object LivePhotoPlatform {
    actual fun openCover(bytes: ByteArray, raster: RasterDecodeContext): RasterFrames {
        val photo = UIImage(data = bytes.toNSData())
        val original = photo.size.useContents { IntSize(width.toInt(), height.toInt()) }
        val target = ImageSize(original.width, original.height).sampled(raster.targetSize, raster.scaleToFill, raster.maxDecodePixels).asIntSize

        val rendered = IOSLivePhotoVideo.renderLivePhotoBitmap(target) { context ->
            CGContextTranslateCTM(context, 0.0, target.height.toDouble())
            CGContextScaleCTM(context, 1.0, -1.0)
            UIGraphicsPushContext(context)

            cleaning({
                photo.drawInRect(CGRectMake(0.0, 0.0, target.width.toDouble(), target.height.toDouble()))
            }, ::UIGraphicsPopContext)
        }

        return IOSLivePhotoFrames(original, target, rendered.asComposeImageBitmap())
    }

    actual suspend fun openVideo(bytes: ByteArray, directory: File?, coverSize: IntSize?, sampleSize: (IntSize) -> IntSize): LivePhotoVideo? {
        val path = "${NSTemporaryDirectory()}rachel-live-photo-${NSUUID().UUIDString}.mov"
        val url = NSURL.fileURLWithPath(path)
        val manager = NSFileManager.defaultManager

        return throwClean({
            check(bytes.toNSData().writeToURL(url, atomically = false))

            val asset = AVURLAsset.URLAssetWithURL(url, options = null)
            val seconds = CMTimeGetSeconds(asset.duration)
            require(seconds.isFinite() && seconds > 0.0)

            val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack
            checkNotNull(track) { "Live Photo video track is unavailable" }

            val original = CGSizeApplyAffineTransform(track.naturalSize, track.preferredTransform).useContents {
                IntSize(abs(width).toInt(), abs(height).toInt())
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
