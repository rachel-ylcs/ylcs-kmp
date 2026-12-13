@file:OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.graphics.*
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

/** Calls that use or destroy the SDK handle must be serialized by the owner. */
class HarmonyNativeVsync private constructor(private var handle: HarmonyNativeVsyncHandle?) : AutoCloseable {
    fun requestFrameWithMultiCallback(callback: (Long) -> Unit): Int {
        val current = requireHandle()
        val token = register(callback)
        val status = OH_NativeVSync_RequestFrameWithMultiCallback(current, frameCallback, token.toCPointer<CPointed>())
        if (status != 0) takeCallback(token)
        return status
    }

    fun requestFrame(callback: (Long) -> Unit): Int {
        val current = requireHandle()
        val token = register(callback)
        val status = OH_NativeVSync_RequestFrame(current, frameCallback, token.toCPointer<CPointed>())
        if (status == 0) {
            takeCallback(singleCallback)
            singleCallback = token
        }
        else takeCallback(token)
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

    fun destroy() {
        val current = handle ?: return
        handle = null
        callbacks.update { requests -> requests.filterValues { it.owner !== this } }
        OH_NativeVSync_Destroy(current)
    }

    override fun close() = destroy()

    private fun requireHandle(): HarmonyNativeVsyncHandle = checkNotNull(handle) { "The native vsync is closed" }

    private var singleCallback = 0L

    private fun register(callback: (Long) -> Unit): Long {
        val token = nextToken.fetchAndAdd(1)
        val request = FrameRequest(this, callback)
        callbacks.update { it + (token to request) }
        return token
    }

    private class FrameRequest(val owner: HarmonyNativeVsync, val callback: (Long) -> Unit)

    companion object {
        fun create(name: String): HarmonyNativeVsync? = OH_NativeVSync_Create(name, name.encodeToByteArray().size.toUInt())?.let(::HarmonyNativeVsync)

        fun createForAssociatedWindow(windowId: ULong, name: String): HarmonyNativeVsync? = OH_NativeVSync_Create_ForAssociatedWindow(windowId, name, name.encodeToByteArray().size.toUInt())?.let(::HarmonyNativeVsync)

        private fun checkStatus(operation: String, status: Int) {
            check(status == 0) { "OpenHarmony $operation failed ($status)" }
        }

        private val nextToken = AtomicLong(1)
        private val callbacks = AtomicReference<Map<Long, FrameRequest>>(emptyMap())

        private fun takeCallback(token: Long): FrameRequest? {
            while (true) {
                val current = callbacks.load()
                val request = current[token] ?: return null
                if (callbacks.compareAndSet(current, current - token)) return request
            }
        }

        // The SDK echoes this opaque token. It never points to Kotlin storage.
        private val frameCallback = staticCFunction { timestamp: Long, data: COpaquePointer? ->
            val request = data?.rawValue?.toLong()?.let(::takeCallback)
            if (request != null) {
                try { request.callback(timestamp) }
                catch (failure: Throwable) { HarmonyLog.error("HarmonyNativeVsync", failure.stackTraceToString()) }
            }
        }
    }
}
