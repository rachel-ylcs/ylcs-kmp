package love.yinlin.foundation.media

import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image

internal expect object VideoNative {
    val requiresRenderingContext: Boolean
    fun create(callback: (Long, Int, Long, String?) -> Unit): Long
    fun mute(handle: Long, revision: Long): Boolean
    fun info(handle: Long, revision: Long): VideoFrameInfo?
    fun renderingContext(canvas: Canvas): VideoRenderingContext?
    fun snapshot(handle: Long, revision: Long, context: VideoRenderingContext?, info: VideoFrameInfo): Image?
    fun rasterSnapshot(handle: Long, revision: Long, info: VideoFrameInfo): Image?
}
