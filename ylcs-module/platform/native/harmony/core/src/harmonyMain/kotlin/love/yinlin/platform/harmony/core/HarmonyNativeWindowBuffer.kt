@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.graphics.*

class HarmonyNativeWindowBuffer internal constructor(internal val handle: CPointer<OHNativeWindowBuffer>) {
    val address: Long get() = handle.rawValue.toLong()

    fun getBufferHandleFromNative(): Long? = OH_NativeWindow_GetBufferHandleFromNative(handle)?.rawValue?.toLong()

    fun destroy() = OH_NativeWindow_DestroyNativeWindowBuffer(handle)

    companion object {
        fun fromNativeBuffer(buffer: HarmonyNativeBuffer): HarmonyNativeWindowBuffer? = OH_NativeWindow_CreateNativeWindowBufferFromNativeBuffer(buffer.handle)?.let(::HarmonyNativeWindowBuffer)

        fun fromSurfaceBuffer(surfaceBuffer: COpaquePointer?): HarmonyNativeWindowBuffer? = OH_NativeWindow_CreateNativeWindowBufferFromSurfaceBuffer(surfaceBuffer)?.let(::HarmonyNativeWindowBuffer)
    }
}
