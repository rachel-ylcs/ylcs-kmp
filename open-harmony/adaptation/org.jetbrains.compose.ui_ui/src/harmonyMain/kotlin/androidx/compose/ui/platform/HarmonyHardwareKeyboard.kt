@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.compose.ui.platform

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import cnames.structs.OH_NativeXComponent
import cnames.structs.OH_NativeXComponent_KeyEvent
import kotlinx.cinterop.*
import platform.harmony.ui.*

internal class HarmonyHardwareKeyboard(private val dispatch: (KeyEvent) -> Boolean) : AutoCloseable {
    private var component: CPointer<OH_NativeXComponent>? = null
    private var leftMeta = false
    private var rightMeta = false

    fun attach(component: CPointer<OH_NativeXComponent>) {
        if (this.component == component) return
        check(component !in keyboards) { "The XComponent already has a Compose keyboard handler" }
        check(OH_NativeXComponent_RegisterKeyEventCallbackWithResult(component, staticCFunction(::onHardwareKey)) == 0) {
            "Could not register the XComponent keyboard handler"
        }
        check(OH_NativeXComponent_RegisterBlurEventCallback(component, staticCFunction(::onHardwareBlur)) == 0) {
            "Could not register the XComponent blur handler"
        }
        close()
        this.component = component
        keyboards[component] = this
    }

    override fun close() {
        component?.let { keyboards.remove(it) }
        component = null
        resetModifiers()
    }

    fun resetModifiers() {
        leftMeta = false
        rightMeta = false
    }

    fun dispatchNativeEvent(component: CPointer<OH_NativeXComponent>): Boolean = memScoped {
        val event = alloc<CPointerVar<OH_NativeXComponent_KeyEvent>>()
        val action = alloc<OH_NativeXComponent_KeyActionVar>()
        val code = alloc<OH_NativeXComponent_KeyCodeVar>()
        if (OH_NativeXComponent_GetKeyEvent(component, event.ptr) != 0 ||
            OH_NativeXComponent_GetKeyEventAction(event.value, action.ptr) != 0 ||
            OH_NativeXComponent_GetKeyEventCode(event.value, code.ptr) != 0) return@memScoped false

        val type = when (action.value) {
            OH_NATIVEXCOMPONENT_KEY_ACTION_DOWN -> KeyEventType.KeyDown
            OH_NATIVEXCOMPONENT_KEY_ACTION_UP -> KeyEventType.KeyUp
            else -> return@memScoped false
        }
        val key = composeKey(code.value) ?: return@memScoped false
        val modifiers = alloc<ULongVar>()
        if (OH_NativeXComponent_GetKeyEventModifierKeyStates(event.value, modifiers.ptr) != 0) return@memScoped false
        if (key == Key.MetaLeft) leftMeta = type == KeyEventType.KeyDown
        if (key == Key.MetaRight) rightMeta = type == KeyEventType.KeyDown

        // ArkUI_ModifierKeyName in ui_input_event.h. This mask does not include Meta.
        val pressed = modifiers.value
        dispatch(KeyEvent(key, type,
            isCtrlPressed = pressed and 1uL != 0uL,
            isShiftPressed = pressed and 2uL != 0uL,
            isAltPressed = pressed and 4uL != 0uL,
            isMetaPressed = leftMeta || rightMeta,
        ))
    }
}

// XComponent callbacks and scene lifetime operations run on the UI thread.
private val keyboards = mutableMapOf<CPointer<OH_NativeXComponent>, HarmonyHardwareKeyboard>()

@Suppress("UNUSED_PARAMETER")
private fun onHardwareKey(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?): Boolean =
    component?.let { keyboards[it]?.dispatchNativeEvent(it) } == true

@Suppress("UNUSED_PARAMETER")
private fun onHardwareBlur(component: CPointer<OH_NativeXComponent>?, window: COpaquePointer?) {
    keyboards[component]?.resetModifiers()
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
