@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import cnames.structs.OH_WindowManager_FrameMetrics
import kotlinx.cinterop.*
import platform.harmony.window.*

class HarmonyFrameMetrics internal constructor(private var handle: CPointer<OH_WindowManager_FrameMetrics>?) {
    internal fun invalidate() { handle = null }

    fun isFirstDrawFrame(): Boolean? = memScoped {
        val handle = handle ?: return@memScoped null
        val value = alloc<BooleanVar>()
        if (OH_WindowManager_FrameMetrics_IsFirstDrawFrame(handle, value.ptr) != 0) null else value.value
    }

    fun getInputHandlingDuration(): ULong? = memScoped {
        val handle = handle ?: return@memScoped null
        val value = alloc<ULongVar>()
        if (OH_WindowManager_FrameMetrics_GetInputHandlingDuration(handle, value.ptr) != 0) null else value.value
    }

    fun getLayoutMeasureDuration(): ULong? = memScoped {
        val handle = handle ?: return@memScoped null
        val value = alloc<ULongVar>()
        if (OH_WindowManager_FrameMetrics_GetLayoutMeasureDuration(handle, value.ptr) != 0) null else value.value
    }

    fun getVsyncTimestamp(): ULong? = memScoped {
        val handle = handle ?: return@memScoped null
        val value = alloc<ULongVar>()
        if (OH_WindowManager_FrameMetrics_GetVsyncTimestamp(handle, value.ptr) != 0) null else value.value
    }
}
