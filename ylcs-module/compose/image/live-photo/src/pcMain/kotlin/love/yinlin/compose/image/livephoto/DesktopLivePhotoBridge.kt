package love.yinlin.compose.image.livephoto

import org.jetbrains.skia.Data

internal expect object DesktopLivePhotoBridge {
    fun open(path: String, info: LongArray): Long

    fun read(handle: Long, timeMillis: Long, pixels: Data, capacity: Int): Boolean

    fun close(handle: Long)
}
