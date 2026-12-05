package org.jetbrains.skiko

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.staticCFunction
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.harmony.graphics.OH_NativeVSync_Create
import platform.harmony.graphics.OH_NativeVSync_RequestFrameWithMultiCallback
import kotlin.coroutines.resume

private const val VSYNC_NAME = "Rachel Skiko"
private val vsync by lazy { OH_NativeVSync_Create(VSYNC_NAME, VSYNC_NAME.length.toUInt()) }

internal suspend fun awaitHarmonyVsync() {
    val handle = vsync ?: return
    suspendCancellableCoroutine { continuation ->
        val reference = StableRef.create(continuation)
        if (OH_NativeVSync_RequestFrameWithMultiCallback(handle, staticCFunction(::resumeFrame), reference.asCPointer()) != 0) {
            reference.dispose()
            continuation.resume(Unit)
        }
    }
}

@Suppress("UNUSED_PARAMETER")
private fun resumeFrame(timestamp: Long, data: COpaquePointer?) {
    val reference = data?.asStableRef<CancellableContinuation<Unit>>() ?: return
    val continuation = reference.get()
    reference.dispose()
    continuation.resume(Unit)
}
