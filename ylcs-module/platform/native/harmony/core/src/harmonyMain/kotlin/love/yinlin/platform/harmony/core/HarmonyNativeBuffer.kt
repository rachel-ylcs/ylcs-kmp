package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.graphics.*

/** A borrowed buffer, valid until the owning window buffer is submitted or aborted. */
@OptIn(ExperimentalForeignApi::class)
class HarmonyNativeBuffer private constructor(private val handle: HarmonyNativeBufferHandle) {
    data class Config(val width: Int, val height: Int, val format: Int, val usage: Int, val stride: Int) {
        val isRgba8888: Boolean get() = format == NATIVEBUFFER_PIXEL_FMT_RGBA_8888.toInt()
    }

    fun getConfig(): Config = memScoped {
        val config = alloc<OH_NativeBuffer_Config>()
        OH_NativeBuffer_GetConfig(handle, config.ptr)
        Config(config.width, config.height, config.format, config.usage, config.stride)
    }

    /** The address is valid until [unmap]. Wait on the window buffer fence before mapping. */
    fun map(): Long? = memScoped {
        val pixels = alloc<COpaquePointerVar>()
        checkStatus("MapBuffer", OH_NativeBuffer_Map(handle, pixels.ptr))
        pixels.value?.rawValue?.toLong()
    }

    fun unmap() {
        checkStatus("UnmapBuffer", OH_NativeBuffer_Unmap(handle))
    }

    companion object {
        fun fromNativeWindowBuffer(windowBufferAddress: Long): HarmonyNativeBuffer = memScoped {
            val windowBuffer = requireNotNull(windowBufferAddress.toCPointer<OHNativeWindowBuffer>())
            val buffer = alloc<HarmonyNativeBufferHandleVar>()
            checkStatus("FromNativeWindowBuffer", OH_NativeBuffer_FromNativeWindowBuffer(windowBuffer, buffer.ptr))
            HarmonyNativeBuffer(checkNotNull(buffer.value))
        }

        private fun checkStatus(operation: String, status: Int) {
            check(status == 0) { "OpenHarmony $operation failed ($status)" }
        }
    }
}
