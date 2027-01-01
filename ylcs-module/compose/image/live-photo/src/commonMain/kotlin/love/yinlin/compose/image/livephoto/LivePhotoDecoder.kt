package love.yinlin.compose.image.livephoto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import love.yinlin.compose.image.core.RasterFrames
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean

/** 复用图片播放的逐帧协议。播放前后显示封面，视频只解码当前所需的帧 */
internal class LivePhotoDecoder(
    private val cover: RasterFrames?,
    private val video: LivePhotoVideo,
    override val durations: IntArray,
) : RasterFrames {

    companion {
        private const val FRAME_MILLIS = 67
        private const val MAX_DURATION_MILLIS = 10_000L

        internal fun timeline(durationMillis: Long): IntArray? {
            if (durationMillis !in 1L .. MAX_DURATION_MILLIS) return null

            val frames = ((durationMillis + FRAME_MILLIS - 1) / FRAME_MILLIS).toInt()

            return IntArray(frames + 2) { index ->
                when (index) {
                    0 -> FRAME_MILLIS
                    frames + 1 -> 0
                    else -> minOf(FRAME_MILLIS.toLong(), durationMillis - (index - 1L) * FRAME_MILLIS).toInt()
                }
            }
        }

        suspend fun open(cover: RasterFrames?, bytes: ByteArray, animated: Boolean, openVideo: suspend (ByteArray, IntSize?) -> LivePhotoVideo?): RasterFrames? {
            if (cover != null && !animated) return cover

            val video = throwClean({
                catchingDefault({ error ->
                    if (error is Error) throw error else null
                }) {
                    openVideo(bytes, cover?.size)
                }
            }) { cover?.close() } ?: return cover

            val durations = if (animated) timeline(video.durationMillis) else null

            if (durations == null && cover != null) {
                throwClean(video::close, cover::close)
                return cover
            }

            return LivePhotoDecoder(cover, video, durations ?: intArrayOf(0))
        }
    }

    override val originalSize: IntSize get() = cover?.originalSize ?: video.originalSize
    override val size: IntSize get() = video.size
    override val repeatCount: Int = 0
    private var poster: ImageBitmap? = null
    private var videoFailed = false

    private suspend fun poster(): ImageBitmap = poster ?: (cover?.frame(0) ?: video.frame(0)).also { poster = it }

    override suspend fun frame(index: Int): ImageBitmap {
        require(index in durations.indices)

        currentCoroutineContext().ensureActive()

        if (index == 0 || index == durations.lastIndex || videoFailed) return poster()

        return catchingDefault({ error ->
            if (error is Error) throw error
            videoFailed = true
            poster()
        }) {
            video.frame((index - 1L) * FRAME_MILLIS)
        }
    }

    override fun close() = cleaning(video::close) { cover?.close() }
}
