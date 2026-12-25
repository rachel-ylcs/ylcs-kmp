package love.yinlin.compose.ui.image

import love.yinlin.compose.image.data.RasterImageData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import kotlinx.coroutines.delay
import love.yinlin.compose.data.ImageQuality
import love.yinlin.compose.image.data.ImageQualityPolicy
import love.yinlin.compose.image.loader.ImageResult
import love.yinlin.compose.image.loader.ImageDecodeException
import love.yinlin.compose.image.decoder.RasterDecoder
import love.yinlin.compose.state.rememberState
import love.yinlin.compose.window.rememberOffScreenWindowState
import love.yinlin.coroutines.Coroutines
import love.yinlin.exception.catchingError
import love.yinlin.exception.cleaning
import kotlin.time.Duration.Companion.milliseconds

internal object RasterImagePresentation {
    @Composable
    fun rememberPainter(result: ImageResult, state: ImageState, quality: ImageQuality): Painter {
        val platform = if (result.isAnimated) rememberPlatformAnimatedPainter(result, state) else null
        if (platform != null) return platform
        val frame = if (result.isAnimated) rememberAnimatedImageFrame(result, state) else null
        return remember(result, frame, quality) {
            val filterQuality = ImageQualityPolicy.from(quality).filterQuality
            if (frame != null) AnimatedImagePainter(frame, result.size, filterQuality)
            else BitmapPainter((result.data as RasterImageData).image, filterQuality = filterQuality)
        }
    }

    @Composable
    private fun rememberAnimatedImageFrame(result: ImageResult, state: ImageState): State<ImageBitmap> {
        val animation = requireNotNull((result.data as? RasterImageData)?.animation)
        val frame = rememberState(result) { (result.data as RasterImageData).image }
        val foreground by rememberOffScreenWindowState()
        val cursor = remember(result) { AnimationCursor(animation.durations.size, animation.repeatCount) }

        LaunchedEffect(result, state.isPlaying, foreground, state.visible) {
            if (!state.isPlaying || !foreground || !state.visible || cursor.next() == null) return@LaunchedEffect
            var decoder: RasterDecoder? = null
            val error = catchingError {
                cleaning({
                    Coroutines.cpu {
                        decoder = animation.openDecoder()
                    }

                    var deadline = withFrameNanos { it } + animation.durations[cursor.index] * 1000000L

                    while (true) {
                        val next = cursor.next() ?: break
                        val nextFrame = Coroutines.cpu { requireNotNull(decoder).frame(next) }
                        var now = withFrameNanos { it }
                        while (now < deadline) {
                            val remaining = (deadline - now) / 1000000L
                            if (remaining > 16L) delay((remaining - 16L).milliseconds)
                            now = withFrameNanos { it }
                        }
                        frame.value = nextFrame
                        cursor.advance(next)
                        deadline = maxOf(deadline, now) + animation.durations[next] * 1000000L
                    }
                }) {
                    Coroutines.wait {
                        Coroutines.cpu { decoder?.close() }
                    }
                }
            }

            if (error != null) state.failure(ImageDecodeException(error))
        }
        return frame
    }
}

private class AnimationCursor(private val frameCount: Int, private val repeatCount: Int) {
    var index = 0
        private set

    private var repeats = 0

    fun next(): Int? = when {
        index < frameCount - 1 -> index + 1
        repeatCount !in 0 .. repeats -> 0
        else -> null
    }

    fun advance(index: Int) {
        require(index == next())
        if (index == 0) repeats++
        this.index = index
    }
}
