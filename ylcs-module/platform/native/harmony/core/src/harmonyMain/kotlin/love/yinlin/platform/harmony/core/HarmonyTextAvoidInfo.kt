@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyTextAvoidInfoType
import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyTextAvoidInfo internal constructor(private var handle: CPointer<HarmonyTextAvoidInfoType>?, private val owned: Boolean) : AutoCloseable {
    fun setPositionY(positionY: Double): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextAvoidInfo_SetPositionY(current, positionY)
    }

    fun setHeight(height: Double): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextAvoidInfo_SetHeight(current, height)
    }

    fun getPositionY(): Double? = read(::OH_TextAvoidInfo_GetPositionY)

    fun getHeight(): Double? = read(::OH_TextAvoidInfo_GetHeight)

    override fun close() {
        val current = handle ?: return
        handle = null
        if (owned) OH_TextAvoidInfo_Destroy(current)
    }

    private fun read(value: (CValuesRef<HarmonyTextAvoidInfoType>?, CValuesRef<DoubleVar>?) -> InputMethod_ErrorCode): Double? = memScoped {
        val current = handle ?: return@memScoped null
        val result = alloc<DoubleVar>()
        if (value(current, result.ptr) != IME_ERR_OK) null else result.value
    }

    companion object {
        fun create(positionY: Double, height: Double): HarmonyTextAvoidInfo? =
            OH_TextAvoidInfo_Create(positionY, height)?.let { HarmonyTextAvoidInfo(it, true) }

        internal fun borrowed(handle: CPointer<HarmonyTextAvoidInfoType>): HarmonyTextAvoidInfo = HarmonyTextAvoidInfo(handle, false)
    }
}
