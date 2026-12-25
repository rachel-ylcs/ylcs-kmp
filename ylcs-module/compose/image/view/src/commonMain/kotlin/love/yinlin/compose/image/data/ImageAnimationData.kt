package love.yinlin.compose.image.data

import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import love.yinlin.compose.data.ImageQuality
import love.yinlin.compose.image.decoder.RasterDecoder

@Stable
internal class ImageAnimationData(
    val bytes: ByteArray,
    val encodedBytes: Long,
    val size: IntSize,
    val durations: IntArray,
    val repeatCount: Int, // -1 表示无限循环，0 表示只播放一次
    val quality: ImageQuality,
    val platform: PlatformImageAnimation? = null,
    private val decoderFactory: suspend () -> RasterDecoder,
) {
    suspend fun openDecoder(): RasterDecoder = decoderFactory()

    fun forCache(): ImageAnimationData = platform?.let { ImageAnimationData(bytes, encodedBytes, size, durations, repeatCount, quality, it.cacheCopy(), decoderFactory) } ?: this
}
