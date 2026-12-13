@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.graphics.*

class HarmonyNativeVsync private constructor(private var handle: HarmonyNativeVsyncHandle?) : AutoCloseable {
    fun requestFrameWithMultiCallback(callback: (Long) -> Unit): Int {
        val current = requireHandle()
        val reference = StableRef.create(callback)
        val status = OH_NativeVSync_RequestFrameWithMultiCallback(current, frameCallback, reference.asCPointer())
        if (status != 0) reference.dispose()
        return status
    }

    override fun close() {
        val current = handle ?: return
        handle = null
        OH_NativeVSync_Destroy(current)
    }

    private fun requireHandle(): HarmonyNativeVsyncHandle = checkNotNull(handle) { "The native vsync is closed" }

    companion object {
        fun create(name: String): HarmonyNativeVsync? = OH_NativeVSync_Create(name, name.length.toUInt())?.let { HarmonyNativeVsync(it) }

        private val frameCallback = staticCFunction(::onFrame)
    }
}

private fun onFrame(timestamp: Long, data: COpaquePointer?) {
    val reference = data?.asStableRef<(Long) -> Unit>() ?: return
    val callback = reference.get()
    reference.dispose()
    callback(timestamp)
}
