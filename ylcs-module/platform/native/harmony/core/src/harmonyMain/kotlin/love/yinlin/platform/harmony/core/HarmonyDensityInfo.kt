@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import cnames.structs.OH_WindowManager_DensityInfo
import kotlinx.cinterop.*
import platform.harmony.window.*

class HarmonyDensityInfo internal constructor(private var handle: CPointer<OH_WindowManager_DensityInfo>?, private val owned: Boolean) : AutoCloseable {
    fun getDefaultDensity(): Float? = read(::OH_WindowManager_DensityInfo_GetDefaultDensity)

    fun getSystemDensity(): Float? = read(::OH_WindowManager_DensityInfo_GetSystemDensity)

    fun getCustomDensity(): Float? = read(::OH_WindowManager_DensityInfo_GetCustomDensity)

    override fun close() {
        val current = handle ?: return
        handle = null
        if (owned) OH_WindowManager_DensityInfo_Release(current)
    }

    private fun read(get: (CValuesRef<OH_WindowManager_DensityInfo>?, CValuesRef<FloatVar>?) -> Int): Float? = memScoped {
        val value = alloc<FloatVar>()
        val current = handle ?: return@memScoped null
        if (get(current, value.ptr) != 0) null else value.value
    }
}
