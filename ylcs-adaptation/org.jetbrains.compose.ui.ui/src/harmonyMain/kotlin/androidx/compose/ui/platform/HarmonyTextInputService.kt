@file:OptIn(ExperimentalForeignApi::class)
@file:Suppress("DEPRECATION")

package androidx.compose.ui.platform

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.input.*
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.awaitCancellation
import love.yinlin.platform.harmony.core.HarmonyAttachOptions
import love.yinlin.platform.harmony.core.HarmonyInputMethodProxy
import love.yinlin.platform.harmony.core.HarmonyLog
import love.yinlin.platform.harmony.core.HarmonyTextConfig
import love.yinlin.platform.harmony.core.HarmonyTextEditorProxy
import platform.harmony.inputmethod.*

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
        val input = attachment?.input
        if (input == null) attachIfReady()
        else reportImeStatus("show keyboard", input.showKeyboard())
    }

    override fun hideSoftwareKeyboard() {
        hideKeyboard()
    }

    fun dismissKeyboard(): Boolean = keyboardRequested && hideKeyboard()

    private fun hideKeyboard(): Boolean {
        keyboardRequested = false
        val input = attachment?.input ?: return false
        return reportImeStatus("hide keyboard", input.hideKeyboard())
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
        val proxy = HarmonyTextEditorProxy.create() ?: return
        val options = HarmonyAttachOptions.create(keyboardRequested)
        if (options == null) {
            proxy.close()
            return
        }
        try {
            if (!registerCallbacks(proxy, active)) return
            active.windowId = windowId
            val input = HarmonyInputMethodProxy.attach(proxy, options) ?: return
            attachment = Attachment(proxy, input, options)
            notifySelection(active.value())
        }
        finally {
            if (attachment == null) releaseEditor(proxy, options)
        }
    }

    private fun detach() {
        val previous = attachment ?: return
        attachment = null
        try { reportImeStatus("detach editor", previous.input.detach()) }
        finally { releaseEditor(previous.editor, previous.options) }
    }

    private fun registerCallbacks(proxy: HarmonyTextEditorProxy, active: HarmonyTextEditor): Boolean = try {
        proxy.setCallbackInMainThread(true)
        proxy.onConfigure = { active.configure(it) }
        proxy.onInsertText = { if (it.isNotEmpty()) active.edit([CommitTextCommand(it, 1)]) }
        proxy.onDeleteForward = { if (it > 0) active.delete(0, it) }
        proxy.onDeleteBackward = { if (it > 0) active.delete(it, 0) }
        proxy.onKeyboardStatus = { if (it == IME_KEYBOARD_STATUS_SHOW || it == IME_KEYBOARD_STATUS_HIDE) keyboardRequested = it == IME_KEYBOARD_STATUS_SHOW }
        proxy.onEnterKey = { active.enter(it) }
        proxy.onSetSelection = { start, end -> active.edit([SetSelectionCommand(start, end)]) }
        proxy.onMoveCursor = { direction ->
            if (direction == IME_DIRECTION_LEFT) active.edit([MoveCursorCommand(-1)])
            else if (direction == IME_DIRECTION_RIGHT) active.edit([MoveCursorCommand(1)])
        }
        proxy.onExtendAction = { if (it == IME_EXTEND_ACTION_SELECT_ALL) active.edit([SetSelectionCommand(0, active.value().text.length)]) }
        proxy.onCopyLeftText = { count -> active.copySurroundingText(true, count) }
        proxy.onCopyRightText = { count -> active.copySurroundingText(false, count) }
        proxy.onTextIndex = { active.value().selection.end }
        proxy.onPrivateCommand = { IME_ERR_UNDEFINED.toInt() }
        proxy.onPreviewText = { text, start, end -> active.setPreviewText(text, start, end).toInt() }
        proxy.onFinishPreview = { active.finishPreview() }
        true
    }
    catch (failure: RuntimeException) {
        HarmonyLog.warn("HarmonyTextInput", failure.message ?: "Compose editor rejected the input method callbacks")
        false
    }

    private fun notifySelection(value: TextFieldValue) {
        val input = attachment?.input ?: return
        if (value.text.length > 8192) return
        val text = if (editor?.isPassword == true) "•".repeat(value.text.length) else value.text
        reportImeStatus("notify selection", input.notifySelectionChange(text, value.selection.min, value.selection.max))
    }

    private class Attachment(
        val editor: HarmonyTextEditorProxy,
        val input: HarmonyInputMethodProxy,
        val options: HarmonyAttachOptions,
    )
}

private fun releaseEditor(editor: HarmonyTextEditorProxy, options: HarmonyAttachOptions) {
    editor.close()
    options.close()
}

private class HarmonyTextEditor(
    private val options: ImeOptions,
    val value: () -> TextFieldValue,
    val edit: (List<EditCommand>) -> Unit,
    val action: ((ImeAction) -> Unit)?,
) {
    var windowId = 0
    val isPassword = options.keyboardType == KeyboardType.Password || options.keyboardType == KeyboardType.NumberPassword

    fun configure(config: HarmonyTextConfig) {
        val selection = value().selection
        config.setInputType(when (options.keyboardType) {
            KeyboardType.Number -> IME_TEXT_INPUT_TYPE_NUMBER
            KeyboardType.Decimal -> IME_TEXT_INPUT_TYPE_NUMBER_DECIMAL
            KeyboardType.Phone -> IME_TEXT_INPUT_TYPE_PHONE
            KeyboardType.Email -> IME_TEXT_INPUT_TYPE_EMAIL_ADDRESS
            KeyboardType.Uri -> IME_TEXT_INPUT_TYPE_URL
            KeyboardType.Password -> IME_TEXT_INPUT_TYPE_VISIBLE_PASSWORD
            KeyboardType.NumberPassword -> IME_TEXT_INPUT_TYPE_NUMBER_PASSWORD
            else -> if (options.singleLine) IME_TEXT_INPUT_TYPE_TEXT else IME_TEXT_INPUT_TYPE_MULTILINE
        })
        config.setEnterKeyType(when (options.imeAction) {
            ImeAction.Done -> IME_ENTER_KEY_DONE
            ImeAction.Go -> IME_ENTER_KEY_GO
            ImeAction.Next -> IME_ENTER_KEY_NEXT
            ImeAction.Previous -> IME_ENTER_KEY_PREVIOUS
            ImeAction.Search -> IME_ENTER_KEY_SEARCH
            ImeAction.Send -> IME_ENTER_KEY_SEND
            else -> if (options.singleLine) IME_ENTER_KEY_DONE else IME_ENTER_KEY_NEWLINE
        })
        config.setWindowId(windowId)
        config.setSelection(selection.min, selection.max)
        config.setPreviewTextSupport(!isPassword)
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

    fun copySurroundingText(before: Boolean, count: Int): String {
        if (isPassword || count <= 0) return ""
        val current = value()
        val text = current.text
        val from = if (before) current.selection.min - minOf(count, current.selection.min) else current.selection.max
        val to = if (before) current.selection.min else from + minOf(count, text.length - from)
        val start = if (from < to && text[from].isLowSurrogate()) from + 1 else from
        val end = if (start < to && text[to - 1].isHighSurrogate()) to - 1 else to
        return text.substring(start, end)
    }
}

private fun String.splitsSurrogatePair(index: Int): Boolean = index in 1 ..< length && this[index - 1].isHighSurrogate() && this[index].isLowSurrogate()

private fun reportImeStatus(operation: String, status: InputMethod_ErrorCode): Boolean {
    if (status == IME_ERR_OK) return true
    HarmonyLog.warn("HarmonyTextInput", "$operation failed: ${status.toInt()}")
    return false
}
