@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)
@file:Suppress("DEPRECATION")

package androidx.compose.ui.platform

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.input.*
import cnames.structs.InputMethod_AttachOptions
import cnames.structs.InputMethod_InputMethodProxy
import cnames.structs.InputMethod_TextConfig
import cnames.structs.InputMethod_TextEditorProxy
import kotlinx.cinterop.*
import kotlinx.coroutines.awaitCancellation
import platform.harmony.inputmethod.*
import platform.harmony.ui.LOG_APP
import platform.harmony.ui.LOG_WARN
import platform.harmony.ui.OH_LOG_Print

/** Connects the focused Compose editor to the system IME. All operations run on the UI thread. */
internal class HarmonyTextInputService : PlatformTextInputService {
    private var windowId = 0
    private var foreground = false
    private var keyboardRequested = false
    private var editor: HarmonyTextEditor? = null
    private var attachment: Attachment? = null

    fun updateWindow(windowId: Int, foreground: Boolean) {
        if (this.windowId != windowId || this.foreground != foreground) detach()
        this.windowId = windowId
        this.foreground = foreground
        attachIfReady()
    }

    suspend fun startInputMethod(request: PlatformTextInputMethodRequest): Nothing {
        val active = HarmonyTextEditor(request.imeOptions, request.value, request.onEditCommand, request.onImeAction)
        setEditor(active)
        try {
            snapshotFlow(request.value).collect { if (editor === active) notifySelection(it) }
            awaitCancellation()
        }
        finally {
            if (editor === active) setEditor(null)
        }
    }

    private var legacyValue = TextFieldValue()
    private var legacyEditor: HarmonyTextEditor? = null

    override fun startInput(value: TextFieldValue, imeOptions: ImeOptions, onEditCommand: (List<EditCommand>) -> Unit, onImeActionPerformed: (ImeAction) -> Unit) {
        legacyValue = value
        val active = HarmonyTextEditor(imeOptions, { legacyValue }, onEditCommand, onImeActionPerformed)
        legacyEditor = active
        setEditor(active)
    }

    override fun stopInput() {
        val legacy = legacyEditor ?: return
        legacyEditor = null
        legacyValue = TextFieldValue()
        if (editor === legacy) setEditor(null)
    }

    override fun updateState(oldValue: TextFieldValue?, newValue: TextFieldValue) {
        val legacy = legacyEditor ?: return
        legacyValue = newValue
        if (editor === legacy) notifySelection(newValue)
    }

    override fun showSoftwareKeyboard() {
        keyboardRequested = true
        val proxy = attachment?.input
        if (proxy == null) attachIfReady()
        else reportImeStatus("show keyboard", OH_InputMethodProxy_ShowKeyboard(proxy))
    }

    override fun hideSoftwareKeyboard() {
        hideKeyboard()
    }

    fun dismissKeyboard(): Boolean = keyboardRequested && hideKeyboard()

    private fun hideKeyboard(): Boolean {
        keyboardRequested = false
        val input = attachment?.input ?: return false
        return reportImeStatus("hide keyboard", OH_InputMethodProxy_HideKeyboard(input))
    }

    fun close() {
        foreground = false
        legacyEditor = null
        legacyValue = TextFieldValue()
        setEditor(null)
    }

    private fun setEditor(next: HarmonyTextEditor?) {
        detach()
        editor = next
        keyboardRequested = next != null
        attachIfReady()
    }

    private fun attachIfReady() {
        val active = editor ?: return
        if (attachment != null || !foreground || windowId <= 0) return
        val nativeEditor = OH_TextEditorProxy_Create() ?: return
        val options = OH_AttachOptions_Create(keyboardRequested)
        if (options == null) {
            OH_TextEditorProxy_Destroy(nativeEditor)
            return
        }
        try {
            if (!registerEditorCallbacks(nativeEditor)) return
            active.windowId = windowId
            active.onKeyboardStatus = { keyboardRequested = it }
            editors[nativeEditor] = active
            val input = memScoped {
                val out = alloc<CPointerVar<InputMethod_InputMethodProxy>>()
                out.value = null
                val status = OH_InputMethodController_Attach(nativeEditor, options, out.ptr)
                if (reportImeStatus("attach editor", status)) out.value else null
            } ?: return
            attachment = Attachment(nativeEditor, input, options)
            notifySelection(active.value())
        }
        finally {
            if (attachment == null) releaseEditor(nativeEditor, options)
        }
    }

    private fun detach() {
        val previous = attachment ?: return
        attachment = null
        editors.remove(previous.editor)
        try {
            reportImeStatus("detach editor", OH_InputMethodController_Detach(previous.input))
        }
        finally {
            releaseEditor(previous.editor, previous.options)
        }
    }

    private fun notifySelection(value: TextFieldValue) {
        val input = attachment?.input ?: return
        if (value.text.length > 8192) return
        val maskText = editor?.isPassword == true
        memScoped {
            val contents = allocArray<UShortVar>(maxOf(1, value.text.length))
            value.text.forEachIndexed { index, character -> contents[index] = (if (maskText) '•' else character).code.toUShort() }
            reportImeStatus("notify selection", OH_InputMethodProxy_NotifySelectionChange(input, contents, value.text.length.toULong(), value.selection.min, value.selection.max))
        }
    }

    private class Attachment(
        val editor: CPointer<InputMethod_TextEditorProxy>,
        val input: CPointer<InputMethod_InputMethodProxy>,
        val options: CPointer<InputMethod_AttachOptions>,
    )
}

private class HarmonyTextEditor(
    val options: ImeOptions,
    val value: () -> TextFieldValue,
    val edit: (List<EditCommand>) -> Unit,
    val action: ((ImeAction) -> Unit)?,
) {
    var windowId = 0
    var onKeyboardStatus: (Boolean) -> Unit = {}
    val isPassword = options.keyboardType == KeyboardType.Password || options.keyboardType == KeyboardType.NumberPassword

    fun configure(config: CPointer<InputMethod_TextConfig>) {
        val selection = value().selection
        OH_TextConfig_SetInputType(config, when (options.keyboardType) {
            KeyboardType.Number -> IME_TEXT_INPUT_TYPE_NUMBER
            KeyboardType.Decimal -> IME_TEXT_INPUT_TYPE_NUMBER_DECIMAL
            KeyboardType.Phone -> IME_TEXT_INPUT_TYPE_PHONE
            KeyboardType.Email -> IME_TEXT_INPUT_TYPE_EMAIL_ADDRESS
            KeyboardType.Uri -> IME_TEXT_INPUT_TYPE_URL
            KeyboardType.Password -> IME_TEXT_INPUT_TYPE_VISIBLE_PASSWORD
            KeyboardType.NumberPassword -> IME_TEXT_INPUT_TYPE_NUMBER_PASSWORD
            else -> if (options.singleLine) IME_TEXT_INPUT_TYPE_TEXT else IME_TEXT_INPUT_TYPE_MULTILINE
        })
        OH_TextConfig_SetEnterKeyType(config, when (options.imeAction) {
            ImeAction.Done -> IME_ENTER_KEY_DONE
            ImeAction.Go -> IME_ENTER_KEY_GO
            ImeAction.Next -> IME_ENTER_KEY_NEXT
            ImeAction.Previous -> IME_ENTER_KEY_PREVIOUS
            ImeAction.Search -> IME_ENTER_KEY_SEARCH
            ImeAction.Send -> IME_ENTER_KEY_SEND
            else -> if (options.singleLine) IME_ENTER_KEY_DONE else IME_ENTER_KEY_NEWLINE
        })
        OH_TextConfig_SetWindowId(config, windowId)
        OH_TextConfig_SetSelection(config, selection.min, selection.max)
        OH_TextConfig_SetPreviewTextSupport(config, !isPassword)
    }

    fun delete(before: Int, after: Int) {
        val current = value()
        if (!current.selection.collapsed) edit([FinishComposingTextCommand(), CommitTextCommand("", 1)])
        else edit([DeleteSurroundingTextInCodePointsCommand(before.coerceIn(0, current.text.length), after.coerceIn(0, current.text.length))])
    }

    fun enter(key: InputMethod_EnterKeyType) {
        val imeAction = when (key) {
            IME_ENTER_KEY_DONE -> ImeAction.Done
            IME_ENTER_KEY_GO -> ImeAction.Go
            IME_ENTER_KEY_NEXT -> ImeAction.Next
            IME_ENTER_KEY_PREVIOUS -> ImeAction.Previous
            IME_ENTER_KEY_SEARCH -> ImeAction.Search
            IME_ENTER_KEY_SEND -> ImeAction.Send
            else -> null
        }
        if (imeAction != null) action?.invoke(imeAction)
        else if (!options.singleLine) edit([CommitTextCommand("\n", 1)])
    }

    fun setPreviewText(text: String, start: Int, end: Int): InputMethod_ErrorCode {
        if (isPassword) return IME_ERR_UNDEFINED
        val current = value()
        val composition = current.composition
        val defaultRange = start == -1 && end == -1
        val lower = if (defaultRange) (composition ?: current.selection).min else start
        val upper = if (defaultRange) (composition ?: current.selection).max else end
        val first = composition?.min ?: 0
        val last = composition?.max ?: current.text.length
        if (lower !in first .. last || upper !in lower .. last ||
            current.text.splitsSurrogatePair(lower) || current.text.splitsSurrogatePair(upper)) return IME_ERR_PARAMCHECK

        if (composition == null) {
            edit([SetSelectionCommand(lower, upper), SetComposingTextCommand(text, 1)])
        }
        else {
            val replacement = current.text.substring(first, lower) + text + current.text.substring(upper, last)
            val cursor = lower + text.length
            edit([SetComposingTextCommand(replacement, 1), SetSelectionCommand(cursor, cursor)])
        }
        return IME_ERR_OK
    }

    fun finishPreview() {
        if (value().composition != null) edit([FinishComposingTextCommand()])
    }

    fun copySurroundingText(before: Boolean, count: Int, output: CPointer<UShortVar>): ULong {
        if (isPassword || count <= 0) return 0uL
        val current = value()
        val text = current.text
        val from = if (before) current.selection.min - minOf(count, current.selection.min) else current.selection.max
        val to = if (before) current.selection.min else from + minOf(count, text.length - from)
        val start = if (from < to && text[from].isLowSurrogate()) from + 1 else from
        val end = if (start < to && text[to - 1].isHighSurrogate()) to - 1 else to
        for (index in start ..< end) output[index - start] = text[index].code.toUShort()
        return (end - start).toULong()
    }
}

// The SDK runs all registered callbacks on the thread that owns the Compose scene.
private val editors = mutableMapOf<CPointer<InputMethod_TextEditorProxy>, HarmonyTextEditor>()

private fun releaseEditor(editor: CPointer<InputMethod_TextEditorProxy>, options: CPointer<InputMethod_AttachOptions>) {
    editors.remove(editor)
    OH_TextEditorProxy_Destroy(editor)
    OH_AttachOptions_Destroy(options)
}

private fun registerEditorCallbacks(editor: CPointer<InputMethod_TextEditorProxy>): Boolean {
    val statuses: List<InputMethod_ErrorCode> = [
        OH_TextEditorProxy_SetCallbackInMainThread(editor, true),
        OH_TextEditorProxy_SetGetTextConfigFunc(editor, staticCFunction { proxy, config ->
            withEditor(proxy) { config?.let(::configure) }
        }),
        OH_TextEditorProxy_SetInsertTextFunc(editor, staticCFunction { proxy, text, length ->
            withEditor(proxy) {
                val inserted = readImeText(text, length)
                if (inserted != null && inserted.isNotEmpty()) edit([CommitTextCommand(inserted, 1)])
            }
        }),
        OH_TextEditorProxy_SetDeleteForwardFunc(editor, staticCFunction { proxy, length ->
            withEditor(proxy) { if (length > 0) delete(0, length) }
        }),
        OH_TextEditorProxy_SetDeleteBackwardFunc(editor, staticCFunction { proxy, length ->
            withEditor(proxy) { if (length > 0) delete(length, 0) }
        }),
        OH_TextEditorProxy_SetSendKeyboardStatusFunc(editor, staticCFunction { proxy, status ->
            withEditor(proxy) {
                if (status == IME_KEYBOARD_STATUS_SHOW || status == IME_KEYBOARD_STATUS_HIDE) onKeyboardStatus(status == IME_KEYBOARD_STATUS_SHOW)
            }
        }),
        OH_TextEditorProxy_SetSendEnterKeyFunc(editor, staticCFunction { proxy, key -> withEditor(proxy) { enter(key) } }),
        OH_TextEditorProxy_SetHandleSetSelectionFunc(editor, staticCFunction { proxy, start, end ->
            withEditor(proxy) { edit([SetSelectionCommand(start, end)]) }
        }),
        OH_TextEditorProxy_SetMoveCursorFunc(editor, staticCFunction { proxy, direction ->
            withEditor(proxy) {
                if (direction == IME_DIRECTION_LEFT) edit([MoveCursorCommand(-1)])
                else if (direction == IME_DIRECTION_RIGHT) edit([MoveCursorCommand(1)])
            }
        }),
        OH_TextEditorProxy_SetHandleExtendActionFunc(editor, staticCFunction { proxy, action ->
            if (action == IME_EXTEND_ACTION_SELECT_ALL) withEditor(proxy) { edit([SetSelectionCommand(0, value().text.length)]) }
        }),
        OH_TextEditorProxy_SetGetLeftTextOfCursorFunc(editor, staticCFunction { proxy, count, buffer, length ->
            copyEditorText(proxy, true, count, buffer, length)
        }),
        OH_TextEditorProxy_SetGetRightTextOfCursorFunc(editor, staticCFunction { proxy, count, buffer, length ->
            copyEditorText(proxy, false, count, buffer, length)
        }),
        OH_TextEditorProxy_SetGetTextIndexAtCursorFunc(editor, staticCFunction { proxy ->
            var index = -1
            withEditor(proxy) { index = value().selection.end }
            index
        }),
        // The SDK also requires a callback for unsupported private commands.
        OH_TextEditorProxy_SetReceivePrivateCommandFunc(editor, staticCFunction { _, _, _ -> IME_ERR_UNDEFINED.toInt() }),
        OH_TextEditorProxy_SetSetPreviewTextFunc(editor, staticCFunction { proxy, text, length, start, end ->
            val preview = readImeText(text, length)
            var result = IME_ERR_PARAMCHECK
            if (preview != null) {
                result = IME_ERR_UNDEFINED
                withEditor(proxy) { result = setPreviewText(preview, start, end) }
            }
            result.toInt()
        }),
        OH_TextEditorProxy_SetFinishTextPreviewFunc(editor, staticCFunction { proxy -> withEditor(proxy) { finishPreview() } }),
    ]
    return statuses.all { reportImeStatus("register editor callback", it) }
}

private fun String.splitsSurrogatePair(index: Int): Boolean =
    index > 0 && index < length && this[index - 1].isHighSurrogate() && this[index].isLowSurrogate()

private fun readImeText(text: CPointer<UShortVar>?, length: ULong): String? {
    if (length == 0uL) return ""
    if (text == null || length > Int.MAX_VALUE.toULong()) return null
    return CharArray(length.toInt()) { text[it].toInt().toChar() }.concatToString()
}

private fun copyEditorText(proxy: CPointer<InputMethod_TextEditorProxy>?, before: Boolean, count: Int, buffer: CPointer<UShortVar>?, length: CPointer<ULongVar>?) {
    if (length == null) return
    length.pointed.value = 0uL
    if (buffer != null) withEditor(proxy) { length.pointed.value = copySurroundingText(before, count, buffer) }
}

private inline fun withEditor(proxy: CPointer<InputMethod_TextEditorProxy>?, action: HarmonyTextEditor.() -> Unit) {
    val editor = editors[proxy] ?: return
    try {
        action(editor)
    }
    catch (_: Exception) {
        OH_LOG_Print(LOG_APP, LOG_WARN, 0u, "HarmonyTextInput", "Compose editor rejected an input method callback")
    }
}

private fun reportImeStatus(operation: String, status: InputMethod_ErrorCode): Boolean {
    if (status == IME_ERR_OK) return true
    OH_LOG_Print(LOG_APP, LOG_WARN, 0u, "HarmonyTextInput", "%{public}s failed: %{public}d", operation, status.toInt())
    return false
}
