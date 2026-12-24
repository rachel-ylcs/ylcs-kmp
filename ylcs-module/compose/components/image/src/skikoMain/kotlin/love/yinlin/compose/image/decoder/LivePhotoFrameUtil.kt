@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)
package love.yinlin.compose.image.decoder

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.compose.image.ImageManager
import love.yinlin.exception.catching
import love.yinlin.exception.throwClean
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.fs.PlatformFileSystem
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.impl.use
import kotlin.uuid.Uuid

internal fun stageLivePhotoVideo(bytes: ByteArray): File {
    val directory = ImageManager.configuration.cacheDirectory ?: PlatformFileSystem.cachePath(ImageManager.context, "Rachel")
    directory.mkdirSync()
    val file = File(directory, "live-photo-${Uuid.random()}.mov")
    return throwClean({
        file.writeSync { it.write(bytes) }
        file
    }) { catching(file::deleteSync) }
}

internal suspend fun renderLivePhotoFrame(image: Image, target: IntSize): ImageBitmap {
    val context = currentCoroutineContext()
    context.ensureActive()
    val bitmap = if (image.width == target.width && image.height == target.height) Bitmap.makeFromImage(image)
    else Bitmap().apply {
        throwClean({
            check(allocPixels(ImageInfo.makeN32Premul(target.width, target.height)))
            val scale = maxOf(target.width.toFloat() / image.width, target.height.toFloat() / image.height)
            val width = image.width * scale
            val height = image.height * scale
            Canvas(this).use { canvas ->
                canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                    Rect.makeXYWH((target.width - width) / 2, (target.height - height) / 2, width, height),
                    SamplingMode.LINEAR, null, false)
            }
        }, ::close)
    }
    return throwClean({
        context.ensureActive()
        bitmap.setImmutable()
        bitmap.asComposeImageBitmap()
    }, bitmap::close)
}
