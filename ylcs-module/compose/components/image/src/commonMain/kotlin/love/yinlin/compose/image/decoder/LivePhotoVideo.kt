package love.yinlin.compose.image.decoder

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.image.data.ImageDecodeOptions

internal interface LivePhotoVideo : AutoCloseable {
    val durationMillis: Long
    val originalSize: IntSize
    val size: IntSize
    suspend fun frame(timeMillis: Long): ImageBitmap
}

internal expect suspend fun openLivePhotoVideo(bytes: ByteArray, options: ImageDecodeOptions, coverSize: IntSize?): LivePhotoVideo
internal expect fun openLivePhotoCover(bytes: ByteArray, options: ImageDecodeOptions): ImageDecoder

