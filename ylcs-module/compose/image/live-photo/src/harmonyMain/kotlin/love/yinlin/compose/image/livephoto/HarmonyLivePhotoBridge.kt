@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.compose.image.livephoto

import kotlinx.cinterop.*
import love.yinlin.compose.image.livephoto.interop.*
import org.jetbrains.skia.impl.NativePointer

internal object HarmonyLivePhotoBridge {
    fun open(path: String, info: LongArray): Long = memScoped {
        val metadata = alloc<LivePhotoInfo>()
        val reader = live_photo_open(path, metadata.ptr) ?: return@memScoped 0L
        info[0] = metadata.width.toLong()
        info[1] = metadata.height.toLong()
        info[2] = metadata.duration_ms
        reader.rawValue.toLong()
    }

    fun read(handle: Long, timeMillis: Long, pixels: NativePointer, capacity: Int): Boolean = live_photo_read(handle.toCPointer(), timeMillis, pixels.toLong().toCPointer<CPointed>(), capacity.toULong()) != 0

    fun close(handle: Long) = live_photo_close(handle.toCPointer())
}
