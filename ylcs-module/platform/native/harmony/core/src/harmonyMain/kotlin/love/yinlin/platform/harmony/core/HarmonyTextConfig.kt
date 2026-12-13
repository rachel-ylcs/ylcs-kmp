@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyCursorInfoType
import love.yinlin.platform.harmony.interop.HarmonyTextAvoidInfoType
import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyTextConfig internal constructor(private var handle: HarmonyInputTextConfigHandle?, private val owned: Boolean) : AutoCloseable {
    data class Selection(val start: Int, val end: Int)

    fun setInputType(type: InputMethod_TextInputType): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextConfig_SetInputType(current, type)
    }

    fun setEnterKeyType(type: InputMethod_EnterKeyType): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextConfig_SetEnterKeyType(current, type)
    }

    fun setPreviewTextSupport(supported: Boolean): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextConfig_SetPreviewTextSupport(current, supported)
    }

    fun setSelection(start: Int, end: Int): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextConfig_SetSelection(current, start, end)
    }

    fun setWindowId(windowId: Int): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextConfig_SetWindowId(current, windowId)
    }

    fun setPlaceholder(placeholder: String): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        val text = allocArray<UShortVar>(maxOf(placeholder.length, 1))
        placeholder.forEachIndexed { index, character -> text[index] = character.code.toUShort() }
        OH_TextConfig_SetPlaceholder(current, text, placeholder.length.toULong())
    }

    fun setAbilityName(name: String): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        val text = allocArray<UShortVar>(maxOf(name.length, 1))
        name.forEachIndexed { index, character -> text[index] = character.code.toUShort() }
        OH_TextConfig_SetAbilityName(current, text, name.length.toULong())
    }

    fun setConsumeKeyEvents(consume: Boolean): InputMethod_ErrorCode = memScoped {
        val current = handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_TextConfig_SetConsumeKeyEvents(current, consume)
    }

    fun getInputType(): InputMethod_TextInputType? = memScoped {
        val current = handle ?: return@memScoped null
        val value = alloc<IntVar>()
        if (OH_TextConfig_GetInputType(current, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getEnterKeyType(): InputMethod_EnterKeyType? = memScoped {
        val current = handle ?: return@memScoped null
        val value = alloc<UIntVar>()
        if (OH_TextConfig_GetEnterKeyType(current, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun isPreviewTextSupported(): Boolean? = memScoped {
        val current = handle ?: return@memScoped null
        val value = alloc<BooleanVar>()
        if (OH_TextConfig_IsPreviewTextSupported(current, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getSelection(): Selection? = memScoped {
        val current = handle ?: return@memScoped null
        val start = alloc<IntVar>()
        val end = alloc<IntVar>()
        if (OH_TextConfig_GetSelection(current, start.ptr, end.ptr) != IME_ERR_OK) null else Selection(start.value, end.value)
    }

    fun getWindowId(): Int? = memScoped {
        val current = handle ?: return@memScoped null
        val value = alloc<IntVar>()
        if (OH_TextConfig_GetWindowId(current, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getPlaceholder(): String? = readText { buffer, length ->
        val current = handle ?: return@readText IME_ERR_UNDEFINED
        OH_TextConfig_GetPlaceholder(current, buffer, length)
    }

    fun getAbilityName(): String? = readText { buffer, length ->
        val current = handle ?: return@readText IME_ERR_UNDEFINED
        OH_TextConfig_GetAbilityName(current, buffer, length)
    }

    fun getConsumeKeyEvents(): Boolean? = memScoped {
        val current = handle ?: return@memScoped null
        val value = alloc<BooleanVar>()
        if (OH_TextConfig_GetConsumeKeyEvents(current, value.ptr) != IME_ERR_OK) null else value.value
    }

    fun getCursorInfo(): HarmonyCursorInfo? = memScoped {
        val current = handle ?: return@memScoped null
        val info = alloc<CPointerVar<HarmonyCursorInfoType>>()
        if (OH_TextConfig_GetCursorInfo(current, info.ptr) != IME_ERR_OK) return@memScoped null
        info.value?.let(HarmonyCursorInfo::borrowed)
    }

    fun getTextAvoidInfo(): HarmonyTextAvoidInfo? = memScoped {
        val current = handle ?: return@memScoped null
        val info = alloc<CPointerVar<HarmonyTextAvoidInfoType>>()
        if (OH_TextConfig_GetTextAvoidInfo(current, info.ptr) != IME_ERR_OK) return@memScoped null
        info.value?.let(HarmonyTextAvoidInfo::borrowed)
    }

    override fun close() {
        val current = handle ?: return
        handle = null
        if (owned) OH_TextConfig_Destroy(current)
    }

    private inline fun readText(read: (CValuesRef<UShortVar>?, CValuesRef<ULongVar>?) -> InputMethod_ErrorCode): String? = memScoped {
        val capacity = 512
        val buffer = allocArray<UShortVar>(capacity)
        val length = alloc<ULongVar> { value = capacity.toULong() }
        if (read(buffer, length.ptr) != IME_ERR_OK) return@memScoped null
        val size = minOf(length.value.toInt(), capacity)
        CharArray(size) { buffer[it].toInt().toChar() }.concatToString()
    }

    companion object {
        fun create(): HarmonyTextConfig? = OH_TextConfig_Create()?.let { HarmonyTextConfig(it, true) }

        internal fun borrowed(handle: HarmonyInputTextConfigHandle): HarmonyTextConfig = HarmonyTextConfig(handle, false)
    }
}
