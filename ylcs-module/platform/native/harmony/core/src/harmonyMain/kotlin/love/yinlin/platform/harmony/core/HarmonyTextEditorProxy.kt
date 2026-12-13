@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.inputmethod.*
import kotlin.coroutines.cancellation.CancellationException

class HarmonyTextEditorProxy private constructor(internal val handle: HarmonyInputTextEditorHandle) : AutoCloseable {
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

    var onPrivateCommand: (() -> Int)? = null
        set(value) {
            field = value
            checkStatus("ReceivePrivateCommand", OH_TextEditorProxy_SetReceivePrivateCommandFunc(handle, staticCFunction { proxy, _, _ -> dispatchPrivateCommand(proxy) }))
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

    override fun close() {
        handlers.remove(handle)
        OH_TextEditorProxy_Destroy(handle)
    }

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

private fun dispatchPrivateCommand(proxy: HarmonyInputTextEditorHandle?): Int =
    dispatch(proxy, IME_ERR_UNDEFINED.toInt()) { onPrivateCommand?.invoke() ?: IME_ERR_UNDEFINED.toInt() }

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
    catch (failure: CancellationException) { throw failure }
    catch (failure: Throwable) {
        HarmonyLog.warn("HarmonyTextEditor", failure.stackTraceToString())
        fallback
    }
}

private fun checkStatus(operation: String, status: InputMethod_ErrorCode) {
    check(status == IME_ERR_OK) { "OpenHarmony $operation failed (${status.toInt()})" }
}
