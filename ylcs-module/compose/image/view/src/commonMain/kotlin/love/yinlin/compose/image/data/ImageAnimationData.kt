package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.graphics.ImageQuality
import love.yinlin.compose.image.core.RasterFrames

@Stable
internal class ImageAnimationData(
    val bytes: ByteArray,
    val encodedBytes: Long,
    val size: IntSize,
    val durations: IntArray,
    val repeatCount: Int, // -1 表示无限循环，0 表示只播放一次
    val quality: ImageQuality,
    val platform: PlatformImageAnimation? = null,
    private val decoderFactory: suspend () -> RasterFrames,
) {
    suspend fun openDecoder(): RasterFrames = decoderFactory()

    val cacheData: ImageAnimationData get() = platform?.let { ImageAnimationData(bytes, encodedBytes, size, durations, repeatCount, quality, it.cacheCopy(), decoderFactory) } ?: this
}
