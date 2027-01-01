package love.yinlin.compose.image.livephoto

import love.yinlin.platform.LibLoader
import love.yinlin.platform.NativeLibApi
import org.jetbrains.skia.Data

@NativeLibApi
internal actual object DesktopLivePhotoBridge {
    init {
        LibLoader.resource("ylcs-module.compose.image.live-photo")
    }

    private external fun openNative(path: ByteArray, info: LongArray): Long
    private external fun readNative(handle: Long, timeMillis: Long, pixels: Long, capacity: Int): Boolean

    actual fun open(path: String, info: LongArray): Long = openNative(path.encodeToByteArray(), info)

    actual fun read(handle: Long, timeMillis: Long, pixels: Data, capacity: Int): Boolean = readNative(handle, timeMillis, pixels.writableData(), capacity)

    actual external fun close(handle: Long)
}
