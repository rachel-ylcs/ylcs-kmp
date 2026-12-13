package org.jetbrains.skiko

import kotlinx.coroutines.suspendCancellableCoroutine
import love.yinlin.platform.harmony.core.HarmonyNativeVsync
import kotlin.coroutines.resume

private const val VSYNC_NAME = "Rachel Skiko"
private val vsync by lazy { HarmonyNativeVsync.create(VSYNC_NAME) }

internal suspend fun awaitHarmonyVsync() {
    val connection = vsync ?: return
    suspendCancellableCoroutine { continuation ->
        if (connection.requestFrameWithMultiCallback { continuation.resume(Unit) } != 0) continuation.resume(Unit)
    }
}
