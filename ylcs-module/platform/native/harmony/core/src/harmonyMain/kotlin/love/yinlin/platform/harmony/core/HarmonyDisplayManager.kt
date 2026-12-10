package love.yinlin.platform.harmony.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.harmony.ui.DISPLAY_MANAGER_OK
import platform.harmony.ui.OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio

@OptIn(ExperimentalForeignApi::class)
object HarmonyDisplayManager {
    fun GetDefaultDisplayVirtualPixelRatio(): Float = memScoped {
        val value = alloc<FloatVar>()
        if (OH_NativeDisplayManager_GetDefaultDisplayVirtualPixelRatio(value.ptr) == DISPLAY_MANAGER_OK && value.value.isFinite() && value.value > 0f) value.value else 1f
    }
}
