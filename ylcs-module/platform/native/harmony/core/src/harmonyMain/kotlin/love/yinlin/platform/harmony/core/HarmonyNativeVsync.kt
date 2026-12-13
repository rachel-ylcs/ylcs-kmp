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

    fun requestFrame(callback: (Long) -> Unit): Int {
        val current = requireHandle()
        pending?.dispose()
        val reference = StableRef.create { timestamp: Long ->
            pending = null
            callback(timestamp)
        }
        pending = reference
        val status = OH_NativeVSync_RequestFrame(current, frameCallback, reference.asCPointer())
        if (status != 0) {
            pending = null
            reference.dispose()
        }
        return status
    }

    fun getPeriod(): Long = memScoped {
        val period = alloc<LongVar>()
        checkStatus("GetPeriod", OH_NativeVSync_GetPeriod(requireHandle(), period.ptr))
        period.value
    }

    fun dvsyncSwitch(enabled: Boolean): Int = OH_NativeVSync_DVSyncSwitch(requireHandle(), enabled)

    fun setExpectedFrameRateRange(min: Int, max: Int, expected: Int): Int = memScoped {
        val range = alloc<OH_NativeVSync_ExpectedRateRange>()
        range.min = min
        range.max = max
        range.expected = expected
        OH_NativeVSync_SetExpectedFrameRateRange(requireHandle(), range.ptr)
    }

    override fun close() {
        val current = handle ?: return
        handle = null
        pending?.dispose()
        pending = null
        OH_NativeVSync_Destroy(current)
    }

    private fun requireHandle(): HarmonyNativeVsyncHandle = checkNotNull(handle) { "The native vsync is closed" }

    private var pending: StableRef<(Long) -> Unit>? = null

    companion object {
        fun create(name: String): HarmonyNativeVsync? = OH_NativeVSync_Create(name, name.encodeToByteArray().size.toUInt())?.let(::HarmonyNativeVsync)

        fun createForAssociatedWindow(windowId: ULong, name: String): HarmonyNativeVsync? = OH_NativeVSync_Create_ForAssociatedWindow(windowId, name, name.encodeToByteArray().size.toUInt())?.let(::HarmonyNativeVsync)

        private fun checkStatus(operation: String, status: Int) {
            check(status == 0) { "OpenHarmony $operation failed ($status)" }
        }

        private val frameCallback = staticCFunction(::onFrame)
    }
}

private fun onFrame(timestamp: Long, data: COpaquePointer?) {
    val reference = data?.asStableRef<(Long) -> Unit>() ?: return
    val callback = reference.get()
    reference.dispose()
    callback(timestamp)
}
