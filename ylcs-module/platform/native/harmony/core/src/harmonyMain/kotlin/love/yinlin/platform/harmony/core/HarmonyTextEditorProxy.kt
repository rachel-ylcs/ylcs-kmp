@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyPrivateCommandType
import kotlinx.cinterop.*
import platform.harmony.inputmethod.*

class HarmonyTextEditorProxy private constructor(private var nativeHandle: HarmonyInputTextEditorHandle?) : AutoCloseable {
    internal val handle get() = checkNotNull(nativeHandle) { "The text editor has been destroyed" }

    var onConfigure: ((HarmonyTextConfig) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("GetTextConfig", OH_TextEditorProxy_SetGetTextConfigFunc(handle, staticCFunction { proxy, config -> dispatchTextConfig(proxy, config) }))
        }

    var onInsertText: ((String) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("InsertText", OH_TextEditorProxy_SetInsertTextFunc(handle, staticCFunction { proxy, text, length -> dispatchInsertText(proxy, text, length) }))
        }

    var onDeleteForward: ((Int) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("DeleteForward", OH_TextEditorProxy_SetDeleteForwardFunc(handle, staticCFunction { proxy, length -> dispatchDeleteForward(proxy, length) }))
        }

    var onDeleteBackward: ((Int) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("DeleteBackward", OH_TextEditorProxy_SetDeleteBackwardFunc(handle, staticCFunction { proxy, length -> dispatchDeleteBackward(proxy, length) }))
        }

    var onKeyboardStatus: ((InputMethod_KeyboardStatus) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("SendKeyboardStatus", OH_TextEditorProxy_SetSendKeyboardStatusFunc(handle, staticCFunction { proxy, status -> dispatchKeyboardStatus(proxy, status) }))
        }

    var onEnterKey: ((InputMethod_EnterKeyType) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("SendEnterKey", OH_TextEditorProxy_SetSendEnterKeyFunc(handle, staticCFunction { proxy, key -> dispatchEnterKey(proxy, key) }))
        }

    var onMoveCursor: ((InputMethod_Direction) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("MoveCursor", OH_TextEditorProxy_SetMoveCursorFunc(handle, staticCFunction { proxy, direction -> dispatchMoveCursor(proxy, direction) }))
        }

    var onSetSelection: ((Int, Int) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("HandleSetSelection", OH_TextEditorProxy_SetHandleSetSelectionFunc(handle, staticCFunction { proxy, start, end -> dispatchSetSelection(proxy, start, end) }))
        }

    var onExtendAction: ((InputMethod_ExtendAction) -> Unit)? = null
        set(value) {
            field = value
            checkStatus("HandleExtendAction", OH_TextEditorProxy_SetHandleExtendActionFunc(handle, staticCFunction { proxy, action -> dispatchExtendAction(proxy, action) }))
        }

    var onCopyLeftText: ((Int) -> String)? = null
        set(value) {
            field = value
            checkStatus("GetLeftTextOfCursor", OH_TextEditorProxy_SetGetLeftTextOfCursorFunc(handle, staticCFunction { proxy, count, text, length -> dispatchCopyText(proxy, true, count, text, length) }))
        }

    var onCopyRightText: ((Int) -> String)? = null
        set(value) {
            field = value
            checkStatus("GetRightTextOfCursor", OH_TextEditorProxy_SetGetRightTextOfCursorFunc(handle, staticCFunction { proxy, count, text, length -> dispatchCopyText(proxy, false, count, text, length) }))
        }

    var onTextIndex: (() -> Int)? = null
        set(value) {
            field = value
            checkStatus("GetTextIndexAtCursor", OH_TextEditorProxy_SetGetTextIndexAtCursorFunc(handle, staticCFunction { proxy -> dispatchTextIndex(proxy) }))
        }

    /** The commands are borrowed and valid only during this callback. */
    var onPrivateCommand: ((List<HarmonyPrivateCommand>) -> Int)? = null
        set(value) {
            field = value
            checkStatus("ReceivePrivateCommand", OH_TextEditorProxy_SetReceivePrivateCommandFunc(handle, staticCFunction { proxy, commands, size ->
                dispatchPrivateCommand(proxy, commands, size)
            }))
        }

    var onPreviewText: ((String, Int, Int) -> Int)? = null
        set(value) {
            field = value
            checkStatus("SetPreviewText", OH_TextEditorProxy_SetSetPreviewTextFunc(handle, staticCFunction { proxy, text, length, start, end -> dispatchPreviewText(proxy, text, length, start, end) }))
        }

    var onFinishPreview: (() -> Unit)? = null
        set(value) {
            field = value
            checkStatus("FinishTextPreview", OH_TextEditorProxy_SetFinishTextPreviewFunc(handle, staticCFunction { proxy -> dispatchFinishPreview(proxy) }))
        }

    fun setCallbackInMainThread(enabled: Boolean) = checkStatus("SetCallbackInMainThread", OH_TextEditorProxy_SetCallbackInMainThread(handle, enabled))

    // This proxy owns registration. Return the Kotlin callback represented by the SDK's trampoline.
    fun getGetTextConfigFunc() = getRegisteredCallback(onConfigure) { OH_TextEditorProxy_GetGetTextConfigFunc(handle, it.reinterpret()) }
    fun getInsertTextFunc() = getRegisteredCallback(onInsertText) { OH_TextEditorProxy_GetInsertTextFunc(handle, it.reinterpret()) }
    fun getDeleteForwardFunc() = getRegisteredCallback(onDeleteForward) { OH_TextEditorProxy_GetDeleteForwardFunc(handle, it.reinterpret()) }
    fun getDeleteBackwardFunc() = getRegisteredCallback(onDeleteBackward) { OH_TextEditorProxy_GetDeleteBackwardFunc(handle, it.reinterpret()) }
    fun getSendKeyboardStatusFunc() = getRegisteredCallback(onKeyboardStatus) { OH_TextEditorProxy_GetSendKeyboardStatusFunc(handle, it.reinterpret()) }
    fun getSendEnterKeyFunc() = getRegisteredCallback(onEnterKey) { OH_TextEditorProxy_GetSendEnterKeyFunc(handle, it.reinterpret()) }
    fun getMoveCursorFunc() = getRegisteredCallback(onMoveCursor) { OH_TextEditorProxy_GetMoveCursorFunc(handle, it.reinterpret()) }
    fun getHandleSetSelectionFunc() = getRegisteredCallback(onSetSelection) { OH_TextEditorProxy_GetHandleSetSelectionFunc(handle, it.reinterpret()) }
    fun getHandleExtendActionFunc() = getRegisteredCallback(onExtendAction) { OH_TextEditorProxy_GetHandleExtendActionFunc(handle, it.reinterpret()) }
    fun getGetLeftTextOfCursorFunc() = getRegisteredCallback(onCopyLeftText) { OH_TextEditorProxy_GetGetLeftTextOfCursorFunc(handle, it.reinterpret()) }
    fun getGetRightTextOfCursorFunc() = getRegisteredCallback(onCopyRightText) { OH_TextEditorProxy_GetGetRightTextOfCursorFunc(handle, it.reinterpret()) }
    fun getGetTextIndexAtCursorFunc() = getRegisteredCallback(onTextIndex) { OH_TextEditorProxy_GetGetTextIndexAtCursorFunc(handle, it.reinterpret()) }
    fun getReceivePrivateCommandFunc() = getRegisteredCallback(onPrivateCommand) { OH_TextEditorProxy_GetReceivePrivateCommandFunc(handle, it.reinterpret()) }
    fun getSetPreviewTextFunc() = getRegisteredCallback(onPreviewText) { OH_TextEditorProxy_GetSetPreviewTextFunc(handle, it.reinterpret()) }
    fun getFinishTextPreviewFunc() = getRegisteredCallback(onFinishPreview) { OH_TextEditorProxy_GetFinishTextPreviewFunc(handle, it.reinterpret()) }

    private inline fun <T> getRegisteredCallback(callback: T?, read: (COpaquePointer) -> InputMethod_ErrorCode): T? = memScoped {
        val registered = alloc<COpaquePointerVar>()
        if (read(registered.ptr) == IME_ERR_OK && registered.value != null) callback else null
    }

    fun destroy() {
        val current = nativeHandle ?: return
        nativeHandle = null
        handlers.remove(current)
        OH_TextEditorProxy_Destroy(current)
    }

    override fun close() = destroy()

    companion object {
        fun create(): HarmonyTextEditorProxy? = OH_TextEditorProxy_Create()?.let { proxy ->
            HarmonyTextEditorProxy(proxy).also { handlers[proxy] = it }
        }
    }
}

private val handlers = mutableMapOf<HarmonyInputTextEditorHandle, HarmonyTextEditorProxy>()

private fun dispatchTextConfig(proxy: HarmonyInputTextEditorHandle?, config: HarmonyInputTextConfigHandle?) = dispatch(proxy, Unit) {
    if (config != null) onConfigure?.invoke(HarmonyTextConfig.borrowed(config))
}

private fun dispatchInsertText(proxy: HarmonyInputTextEditorHandle?, text: CPointer<UShortVar>?, length: ULong) = dispatch(proxy, Unit) {
    onInsertText?.let { callback -> readImeText(text, length)?.let(callback) }
}

private fun dispatchDeleteForward(proxy: HarmonyInputTextEditorHandle?, length: Int) = dispatch(proxy, Unit) {
    if (length > 0) onDeleteForward?.invoke(length)
}

private fun dispatchDeleteBackward(proxy: HarmonyInputTextEditorHandle?, length: Int) = dispatch(proxy, Unit) {
    if (length > 0) onDeleteBackward?.invoke(length)
}

private fun dispatchKeyboardStatus(proxy: HarmonyInputTextEditorHandle?, status: InputMethod_KeyboardStatus) = dispatch(proxy, Unit) {
    onKeyboardStatus?.invoke(status)
}

private fun dispatchEnterKey(proxy: HarmonyInputTextEditorHandle?, key: InputMethod_EnterKeyType) = dispatch(proxy, Unit) {
    onEnterKey?.invoke(key)
}

private fun dispatchMoveCursor(proxy: HarmonyInputTextEditorHandle?, direction: InputMethod_Direction) = dispatch(proxy, Unit) {
    onMoveCursor?.invoke(direction)
}

private fun dispatchSetSelection(proxy: HarmonyInputTextEditorHandle?, start: Int, end: Int) = dispatch(proxy, Unit) {
    onSetSelection?.invoke(start, end)
}

private fun dispatchExtendAction(proxy: HarmonyInputTextEditorHandle?, action: InputMethod_ExtendAction) = dispatch(proxy, Unit) {
    onExtendAction?.invoke(action)
}

private fun dispatchCopyText(proxy: HarmonyInputTextEditorHandle?, before: Boolean, count: Int, text: CPointer<UShortVar>?, length: CPointer<ULongVar>?) {
    if (length == null) return
    length.pointed.value = 0uL
    if (text == null) return
    val surrounding = dispatch(proxy, "") { (if (before) onCopyLeftText else onCopyRightText)?.invoke(count) ?: "" }
    val size = minOf(surrounding.length, maxOf(count, 0))
    for (index in 0 ..< size) text[index] = surrounding[index].code.toUShort()
    length.pointed.value = size.toULong()
}

private fun dispatchTextIndex(proxy: HarmonyInputTextEditorHandle?): Int = dispatch(proxy, -1) { onTextIndex?.invoke() ?: -1 }

private fun dispatchPrivateCommand(
    proxy: HarmonyInputTextEditorHandle?,
    commands: CPointer<CPointerVar<HarmonyPrivateCommandType>>?,
    size: ULong,
): Int = dispatch(proxy, IME_ERR_UNDEFINED.toInt()) {
    val callback = onPrivateCommand ?: return@dispatch IME_ERR_UNDEFINED.toInt()
    if (size == 0UL) return@dispatch callback(emptyList())
    if (commands == null || size > Int.MAX_VALUE.toULong()) return@dispatch IME_ERR_PARAMCHECK.toInt()
    val borrowed = (0 ..< size.toInt()).mapNotNull { index -> commands[index]?.let(HarmonyPrivateCommand::borrowed) }
    try { callback(borrowed) }
    finally { borrowed.forEach(HarmonyPrivateCommand::close) }
}

private fun dispatchPreviewText(proxy: HarmonyInputTextEditorHandle?, text: CPointer<UShortVar>?, length: ULong, start: Int, end: Int): Int {
    val preview = readImeText(text, length) ?: return IME_ERR_PARAMCHECK.toInt()
    return dispatch(proxy, IME_ERR_UNDEFINED.toInt()) { onPreviewText?.invoke(preview, start, end) ?: IME_ERR_UNDEFINED.toInt() }
}

private fun dispatchFinishPreview(proxy: HarmonyInputTextEditorHandle?) = dispatch(proxy, Unit) {
    onFinishPreview?.invoke()
}

private fun readImeText(text: CPointer<UShortVar>?, length: ULong): String? {
    if (length == 0uL) return ""
    if (text == null || length > Int.MAX_VALUE.toULong()) return null
    return CharArray(length.toInt()) { text[it].toInt().toChar() }.concatToString()
}

private inline fun <T> dispatch(proxy: HarmonyInputTextEditorHandle?, fallback: T, block: HarmonyTextEditorProxy.() -> T): T {
    val handler = handlers[proxy] ?: return fallback
    return try { handler.block() }
    catch (failure: Throwable) {
        HarmonyLog.warn("HarmonyTextEditor", failure.stackTraceToString())
        fallback
    }
}

private fun checkStatus(operation: String, status: InputMethod_ErrorCode) {
    check(status == IME_ERR_OK) { "OpenHarmony $operation failed (${status.toInt()})" }
}
