@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyArkUIContextType
import love.yinlin.platform.harmony.interop.HarmonyPrivateCommandType
import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyInputMethodProxy private constructor(private var handle: HarmonyInputMethodHandle?) {
    fun showKeyboard(): InputMethod_ErrorCode = OH_InputMethodProxy_ShowKeyboard(requireHandle())

    fun showTextInput(options: HarmonyAttachOptions): InputMethod_ErrorCode = OH_InputMethodProxy_ShowTextInput(requireHandle(), options.handle)

    fun hideKeyboard(): InputMethod_ErrorCode = OH_InputMethodProxy_HideKeyboard(requireHandle())

    fun notifySelectionChange(text: String, start: Int, end: Int): InputMethod_ErrorCode = memScoped {
        val characters = allocArray<UShortVar>(maxOf(1, text.length))
        text.forEachIndexed { index, character -> characters[index] = character.code.toUShort() }
        OH_InputMethodProxy_NotifySelectionChange(requireHandle(), characters, text.length.toULong(), start, end)
    }

    fun notifyConfigurationChange(enterKey: InputMethod_EnterKeyType, textType: InputMethod_TextInputType): InputMethod_ErrorCode =
        OH_InputMethodProxy_NotifyConfigurationChange(requireHandle(), enterKey, textType)

    fun notifyCursorUpdate(cursorInfo: HarmonyCursorInfo): InputMethod_ErrorCode = memScoped {
        val current = cursorInfo.handle ?: return@memScoped IME_ERR_UNDEFINED
        OH_InputMethodProxy_NotifyCursorUpdate(requireHandle(), current)
    }

    fun sendPrivateCommand(commands: List<HarmonyPrivateCommand>): InputMethod_ErrorCode = memScoped {
        val array = allocArray<CPointerVar<HarmonyPrivateCommandType>>(maxOf(commands.size, 1))
        commands.forEachIndexed { index, command -> array[index] = command.handle }
        OH_InputMethodProxy_SendPrivateCommand(requireHandle(), array, commands.size.toULong())
    }

    fun detach(): InputMethod_ErrorCode {
        val current = handle ?: return IME_ERR_OK
        handle = null
        return OH_InputMethodController_Detach(current)
    }

    private fun requireHandle(): HarmonyInputMethodHandle = checkNotNull(handle) { "The input method connection is detached" }

    companion object {
        fun attach(editor: HarmonyTextEditorProxy, options: HarmonyAttachOptions): HarmonyInputMethodProxy? = memScoped {
            val input = alloc<HarmonyInputMethodHandleVar>()
            input.value = null
            if (OH_InputMethodController_Attach(editor.handle, options.handle, input.ptr) != IME_ERR_OK) return@memScoped null
            input.value?.let { HarmonyInputMethodProxy(it) }
        }

        fun attachWithUIContext(context: CPointer<HarmonyArkUIContextType>, editor: HarmonyTextEditorProxy, options: HarmonyAttachOptions): HarmonyInputMethodProxy? = memScoped {
            val input = alloc<HarmonyInputMethodHandleVar>()
            input.value = null
            if (OH_InputMethodController_AttachWithUIContext(context, editor.handle, options.handle, input.ptr) != IME_ERR_OK) return@memScoped null
            input.value?.let { HarmonyInputMethodProxy(it) }
        }
    }
}
