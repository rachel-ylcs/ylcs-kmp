@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyCursorInfoType
import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyCursorInfo internal constructor(internal var handle: CPointer<HarmonyCursorInfoType>?, private val owned: Boolean) : AutoCloseable {
    data class Rect(val left: Double, val top: Double, val width: Double, val height: Double)

    fun setRect(left: Double, top: Double, width: Double, height: Double): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_CursorInfo_SetRect(current, left, top, width, height)
    }

    fun getRect(): Rect? = memScoped {
        val current = handle ?: return@memScoped null
        val left = alloc<DoubleVar>()
        val top = alloc<DoubleVar>()
        val width = alloc<DoubleVar>()
        val height = alloc<DoubleVar>()
        if (OH_CursorInfo_GetRect(current, left.ptr, top.ptr, width.ptr, height.ptr) != IME_ERR_OK) null else Rect(left.value, top.value, width.value, height.value)
    }

    override fun close() {
        val current = handle ?: return
        handle = null
        if (owned) OH_CursorInfo_Destroy(current)
    }

    companion object {
        fun create(left: Double, top: Double, width: Double, height: Double): HarmonyCursorInfo? =
            OH_CursorInfo_Create(left, top, width, height)?.let { HarmonyCursorInfo(it, true) }

        internal fun borrowed(handle: CPointer<HarmonyCursorInfoType>): HarmonyCursorInfo = HarmonyCursorInfo(handle, false)
    }
}
