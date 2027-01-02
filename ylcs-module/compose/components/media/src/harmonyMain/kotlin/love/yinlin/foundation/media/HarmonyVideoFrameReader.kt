package love.yinlin.foundation.media

import androidx.compose.ui.unit.IntSize
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.throwClean
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.AudioUsage
import org.jetbrains.skia.Image
import kotlin.time.Duration.Companion.milliseconds

/** 在一个协程内按递增时间读取本地静音视频。调用方拥有返回的 Skia Image。 */
class HarmonyVideoFrameReader private constructor(
    private val player: HarmonyAVPlayer,
    val durationMillis: Long,
    val originalSize: IntSize,
) : AutoCloseable {
    private var started = false

    suspend fun frame(timeMillis: Long): Image {
        if (!started) {
            if (timeMillis > 0L) player.seek(timeMillis)
            player.play()
            started = true
        }
        val frame = Coroutines.timeoutOrNull(1500.milliseconds) {
            var result: Image? = null
            while (result == null && player.videoFrames.receiveCatching().isSuccess) {
                player.state()
                if (player.position() + 33L >= timeMillis) result = player.videoFrame()
            }
            result
        }
        return checkNotNull(frame) { "Harmony video frame is unavailable" }
    }

    override fun close() = player.close()

    companion {
        suspend fun open(path: String): HarmonyVideoFrameReader {
            val player = HarmonyAVPlayer(AudioUsage.Movie)
            return throwClean({
                player.prepare(path, video = true, localFile = true)
                player.mute()
                val size = player.videoSize()
                check(size.width > 0 && size.height > 0) { "Harmony video dimensions are unavailable" }
                HarmonyVideoFrameReader(player, player.duration(), size)
            }, player::close)
        }
    }
}
