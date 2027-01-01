package love.yinlin.compose.image.livephoto

import love.yinlin.platform.LibLoader
import love.yinlin.platform.NativeLibApi
import org.jetbrains.skia.impl.NativePointer

@NativeLibApi
internal actual object DesktopLivePhotoBridge {
    private val loaded by lazy {
        try {
            LibLoader.resource("ylcs-module.compose.image.live-photo")
        }
        catch (error: LinkageError) {
            throw IllegalStateException("Cannot load the Live Photo JNI library", error)
        }
    }

    actual fun open(path: String, info: LongArray): Long {
        loaded
        return openNative(path.encodeToByteArray(), info)
    }

    private external fun openNative(path: ByteArray, info: LongArray): Long
    actual external fun read(handle: Long, timeMillis: Long, pixels: NativePointer, capacity: Int): Boolean
    actual external fun close(handle: Long)
}
