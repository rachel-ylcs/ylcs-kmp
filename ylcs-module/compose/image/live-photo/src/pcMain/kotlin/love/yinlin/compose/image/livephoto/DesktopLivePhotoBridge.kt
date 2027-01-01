package love.yinlin.compose.image.livephoto

import org.jetbrains.skia.impl.NativePointer

internal expect object DesktopLivePhotoBridge {
    fun open(path: String, info: LongArray): Long
    fun read(handle: Long, timeMillis: Long, pixels: NativePointer, capacity: Int): Boolean
    fun close(handle: Long)
}
