@file:OptIn(ExperimentalForeignApi::class)
package androidx.compose.ui.platform

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.platform.harmony.core.HarmonyKeyAction
import love.yinlin.platform.harmony.core.HarmonyKeyEvent
import love.yinlin.platform.harmony.core.HarmonyXComponent
import platform.harmony.ui.*

internal class HarmonyHardwareKeyboard(private val dispatch: (KeyEvent) -> Boolean) : AutoCloseable {
    private var component: HarmonyXComponent? = null
    private var observation: AutoCloseable? = null
    private var leftMeta = false
    private var rightMeta = false

    fun attach(component: HarmonyXComponent) {
        if (this.component == component) return
        val next = component.observeKeyboard(::dispatchKeyEvent, ::resetModifiers)
        observation?.close()
        observation = next
        this.component = component
    }

    override fun close() {
        observation?.close()
        observation = null
        component = null
        resetModifiers()
    }

    fun resetModifiers() {
        leftMeta = false
        rightMeta = false
    }

    private fun dispatchKeyEvent(event: HarmonyKeyEvent): Boolean {
        val key = composeKey(event.code) ?: return false
        val type = if (event.action == HarmonyKeyAction.Down) KeyEventType.KeyDown else KeyEventType.KeyUp
        if (key == Key.MetaLeft) leftMeta = type == KeyEventType.KeyDown
        if (key == Key.MetaRight) rightMeta = type == KeyEventType.KeyDown

        // ArkUI_ModifierKeyName in ui_input_event.h. This mask does not include Meta.
        val pressed = event.modifiers
        return dispatch(KeyEvent(key, type,
            isCtrlPressed = pressed and 1uL != 0uL,
            isShiftPressed = pressed and 2uL != 0uL,
            isAltPressed = pressed and 4uL != 0uL,
            isMetaPressed = leftMeta || rightMeta,
        ))
    }
}

private fun composeKey(code: Int): Key? = when (code) {
    in KEY_A .. KEY_Z -> Key(Key.A.keyCode + code - KEY_A)
    KEY_0 -> Key.Zero
    in KEY_1 .. KEY_9 -> Key(Key.One.keyCode + code - KEY_1)
    in KEY_F1 .. KEY_F12 -> Key(Key.F1.keyCode + code - KEY_F1)
    KEY_NUMPAD_0 -> Key.NumPad0
    in KEY_NUMPAD_1 .. KEY_NUMPAD_9 -> Key(Key.NumPad1.keyCode + code - KEY_NUMPAD_1)
    KEY_DPAD_UP -> Key.DirectionUp
    KEY_DPAD_DOWN -> Key.DirectionDown
    KEY_DPAD_LEFT -> Key.DirectionLeft
    KEY_DPAD_RIGHT -> Key.DirectionRight
    KEY_DPAD_CENTER -> Key.DirectionCenter
    KEY_COMMA -> Key.Comma
    KEY_PERIOD -> Key.Period
    KEY_ALT_LEFT -> Key.AltLeft
    KEY_ALT_RIGHT -> Key.AltRight
    KEY_SHIFT_LEFT -> Key.ShiftLeft
    KEY_SHIFT_RIGHT -> Key.ShiftRight
    KEY_TAB -> Key.Tab
    KEY_SPACE -> Key.Spacebar
    KEY_ENTER -> Key.Enter
    KEY_DEL -> Key.Backspace
    KEY_GRAVE -> Key.Grave
    KEY_MINUS -> Key.Minus
    KEY_EQUALS -> Key.Equals
    KEY_LEFT_BRACKET -> Key.LeftBracket
    KEY_RIGHT_BRACKET -> Key.RightBracket
    KEY_BACKSLASH -> Key.Backslash
    KEY_SEMICOLON -> Key.Semicolon
    KEY_APOSTROPHE -> Key.Apostrophe
    KEY_SLASH -> Key.Slash
    KEY_PAGE_UP -> Key.PageUp
    KEY_PAGE_DOWN -> Key.PageDown
    KEY_ESCAPE -> Key.Escape
    KEY_FORWARD_DEL -> Key.Delete
    KEY_CTRL_LEFT -> Key.CtrlLeft
    KEY_CTRL_RIGHT -> Key.CtrlRight
    KEY_META_LEFT -> Key.MetaLeft
    KEY_META_RIGHT -> Key.MetaRight
    KEY_MOVE_HOME -> Key.MoveHome
    KEY_MOVE_END -> Key.MoveEnd
    KEY_INSERT -> Key.Insert
    KEY_COPY -> Key.Copy
    KEY_PASTE -> Key.Paste
    KEY_CUT -> Key.Cut
    KEY_NUMPAD_DIVIDE -> Key.NumPadDivide
    KEY_NUMPAD_MULTIPLY -> Key.NumPadMultiply
    KEY_NUMPAD_SUBTRACT -> Key.NumPadSubtract
    KEY_NUMPAD_ADD -> Key.NumPadAdd
    KEY_NUMPAD_DOT -> Key.NumPadDot
    KEY_NUMPAD_COMMA -> Key.NumPadComma
    KEY_NUMPAD_ENTER -> Key.NumPadEnter
    KEY_NUMPAD_EQUALS -> Key.NumPadEquals
    else -> null
}
