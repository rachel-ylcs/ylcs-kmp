package androidx.compose.foundation.text

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key

internal actual fun KeyEvent.cancelsTextSelection(): Boolean = key == Key.Escape

internal actual fun showCharacterPalette() {}
