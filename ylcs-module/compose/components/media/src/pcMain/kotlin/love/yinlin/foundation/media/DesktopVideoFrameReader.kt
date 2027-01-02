package love.yinlin.foundation.media

import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.cleaning
import love.yinlin.exception.throwClean
import org.jetbrains.skia.Image
import kotlin.time.Duration.Companion.milliseconds

/** 在一个协程内依次读取本地视频的静音帧。调用方拥有返回的 Skia Image。 */
class DesktopVideoFrameReader private constructor(
    private val backend: AudioBackend,
    val durationMillis: Long,
    val originalSize: IntSize,
) : AutoCloseable {
    private var lastTime = 0L
    private var playing = false

    suspend fun frame(timeMillis: Long): Image {
        val revision = backend.revision
        val before = backend.withHandle(null) { VideoNative.info(it, revision) }
        val info = if (lastTime == timeMillis && before != null) before
        else {
            val position = backend.query().position
            if (timeMillis < lastTime || timeMillis - position > 180L) check(backend.seek(timeMillis))
            if (!playing) {
                check(backend.play())
                playing = true
            }
            awaitFrame(backend, timeMillis, before?.serial)
        }
        lastTime = timeMillis
        return checkNotNull(backend.withHandle(null) { VideoNative.rasterSnapshot(it, revision, info) }) { "Cannot copy desktop video frame" }
    }

    override fun close() = cleaning(backend::stopNow, backend::release)

    companion {
        suspend fun open(path: String): DesktopVideoFrameReader {
            val backend = AudioBackend(create = VideoNative::create)
            return throwClean({
                backend.init()
                val revision = backend.nextRequest()
                check(backend.load(path, revision)) { "Cannot load desktop video" }
                check(backend.withHandle(false) { VideoNative.mute(it, revision) }) { "Cannot mute desktop video" }
                check(backend.play())
                val info = awaitFrame(backend)
                check(backend.pause())
                DesktopVideoFrameReader(backend, backend.query().duration, IntSize(info.width, info.height))
            }) {
                cleaning(backend::stopNow, backend::release)
            }
        }

        private suspend fun awaitFrame(backend: AudioBackend, timeMillis: Long = 0L, previous: Long? = null): VideoFrameInfo {
            val revision = backend.revision
            val changedFrame = Coroutines.timeoutOrNull(if (previous == null) 3500.milliseconds else 350.milliseconds) {
                var frame: VideoFrameInfo? = null
                while (frame == null) {
                    (val position, val duration, val error) = backend.query()
                    check(error == 0L) { "Desktop video backend error $error" }
                    val info = backend.withHandle(null) { VideoNative.info(it, revision) }
                    if (info != null && info.serial != previous && duration > 0L && position + 33L >= timeMillis) frame = info
                    else delay(8.milliseconds)
                }
                frame
            }
            return changedFrame ?: checkNotNull(backend.withHandle(null) { VideoNative.info(it, revision) }) { "Desktop video frame is unavailable" }
        }
    }
}
