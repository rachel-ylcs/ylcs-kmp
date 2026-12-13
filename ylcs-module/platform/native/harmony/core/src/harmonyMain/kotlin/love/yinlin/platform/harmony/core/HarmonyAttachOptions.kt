@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyAttachOptions internal constructor(internal val handle: HarmonyInputAttachOptionsHandle) : AutoCloseable {
    fun isShowKeyboard(): Boolean? = memScoped {
        val value = alloc<BooleanVar>()
        if (OH_AttachOptions_IsShowKeyboard(handle, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getRequestKeyboardReason(): Int? = memScoped {
        val value = alloc<IntVar>()
        if (OH_AttachOptions_GetRequestKeyboardReason(handle, value.ptr) != IME_ERR_OK) null else value.value
    }

    override fun close() = OH_AttachOptions_Destroy(handle)

    companion object {
        fun create(showKeyboard: Boolean): HarmonyAttachOptions? = OH_AttachOptions_Create(showKeyboard)?.let(::HarmonyAttachOptions)

        fun createWithRequestKeyboardReason(showKeyboard: Boolean, reason: InputMethod_RequestKeyboardReason): HarmonyAttachOptions? =
            OH_AttachOptions_CreateWithRequestKeyboardReason(showKeyboard, reason)?.let(::HarmonyAttachOptions)
    }
}
