@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package love.yinlin.compose.image.livephoto

import kotlinx.cinterop.CPointed
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toCPointer
import love.yinlin.compose.image.livephoto.interop.LivePhotoInfo
import love.yinlin.compose.image.livephoto.interop.live_photo_close
import love.yinlin.compose.image.livephoto.interop.live_photo_open
import love.yinlin.compose.image.livephoto.interop.live_photo_read
import org.jetbrains.skia.impl.NativePointer

internal actual object DesktopLivePhotoBridge {
    actual fun open(path: String, info: LongArray): Long = memScoped {
        val metadata = alloc<LivePhotoInfo>()
        val reader = live_photo_open(path, metadata.ptr) ?: return@memScoped 0L
        info[0] = metadata.width.toLong()
        info[1] = metadata.height.toLong()
        info[2] = metadata.duration_ms
        reader.rawValue.toLong()
    }

    actual fun read(handle: Long, timeMillis: Long, pixels: NativePointer, capacity: Int): Boolean =
        live_photo_read(handle.toCPointer(), timeMillis, pixels.toLong().toCPointer<CPointed>(), capacity.toULong()) != 0

    actual fun close(handle: Long) = live_photo_close(handle.toCPointer())
}
