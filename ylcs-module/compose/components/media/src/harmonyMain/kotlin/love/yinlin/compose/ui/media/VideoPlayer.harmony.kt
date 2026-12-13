@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.compose.ui.media

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.*
import love.yinlin.concurrent.atomic
import love.yinlin.coroutines.Coroutines
import love.yinlin.coroutines.mainImmediateContext
import love.yinlin.extension.catchingError
import love.yinlin.extension.cleaning
import love.yinlin.foundation.PlatformContext
import love.yinlin.media.HarmonyPlayback
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import love.yinlin.platform.harmony.core.HarmonyAVPlayer.AudioUsage

@Stable
private class HarmonyVideoController(topBar: VideoActionBar.Factory, bottomBar: VideoActionBar.Factory) : VideoController(topBar, bottomBar) {
    private val scope = CoroutineScope(SupervisorJob() + mainImmediateContext)
    private val released = atomic(false)
    private val paint = Paint().apply { isAntiAlias = true }
    private var frame by mutableStateOf<Image?>(null)
    private var loadJob: Job? = null
    private var frameJob: Job? = null
    private val playback = HarmonyPlayback(
        scope = scope,
        usage = AudioUsage.Movie,
        onChanged = {
            position = it.position
            duration = it.duration
            isPlaying = it.playing
            if (it.error != null) error = it.error
        },
        onEnded = ::replayVideo
    )

    private fun replayVideo() {
        if (!released.value && url != null) playback.play()
    }

    override fun load(path: String) = Coroutines.dispatchUI {
        if (!released.value && (url != path || error != null)) {
            loadJob?.cancel()
            frameJob?.cancel()
            replaceFrame(null)
            url = path
            error = null

            loadJob = scope.launch {
                val failure = catchingError { playback.load(path, playing = true, video = true, loop = true) }
                if (failure != null) error = failure
                else startFrames()
            }
        }
    }

    private fun startFrames() {
        frameJob = scope.launch {
            val current = playback.source ?: return@launch
            while (current.videoFrames.receiveCatching().isSuccess && playback.source === current) {
                var next: Image? = null

                cleaning({
                    val failure = catchingError { Coroutines.io { next = current.videoFrame() } }
                    if (failure != null) {
                        playback.stop()
                        replaceFrame(null)
                        error = failure
                        return@launch
                    }

                    if (isActive && playback.source === current) {
                        next?.let {
                            replaceFrame(it)
                            next = null
                        }
                    }
                }) {
                    next?.close()
                }
            }
        }
    }

    private fun replaceFrame(next: Image?) {
        val previous = frame
        frame = next
        previous?.close()
    }

    override fun play() = Coroutines.dispatchUI { if (!released.value) playback.play() }

    override fun pause() = Coroutines.dispatchUI { if (!released.value) playback.pause() }

    override fun stop() = Coroutines.dispatchUI {
        if (!released.value) {
            loadJob?.cancel()
            frameJob?.cancel()
            playback.stop()
            replaceFrame(null)
            url = null
            error = null
        }
    }

    override fun seek(position: Long) = Coroutines.dispatchUI { if (!released.value) playback.seek(position) }

    override fun releaseController() {
        if (!released.compareAndSet(expect = false, update = true)) return

        Coroutines.dispatchUI {
            scope.cancel()
            playback.close()
            replaceFrame(null)
            paint.close()
            url = null
            error = null
        }
    }

    @Composable
    override fun SurfaceContent(modifier: Modifier) {
        Canvas(modifier) {
            drawRect(Color.Black)
            val image = frame ?: return@Canvas
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val ratio = image.width.toFloat() / image.height
            val width = minOf(size.width, size.height * ratio)
            val height = width / ratio
            drawIntoCanvas { output ->
                output.skiaCanvas.drawImageRect(
                    image = image,
                    src = Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                    dst = Rect.makeXYWH((size.width - width) / 2, (size.height - height) / 2, width, height),
                    samplingMode = SamplingMode.LINEAR,
                    paint = paint,
                    strict = false
                )
            }
        }
    }
}

actual fun buildVideoController(
    context: PlatformContext,
    topBar: VideoActionBar.Factory,
    bottomBar: VideoActionBar.Factory,
): VideoController = HarmonyVideoController(topBar, bottomBar)
