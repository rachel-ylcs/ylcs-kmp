package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/** Geometry is in dp, relative to the Ability's main window. */
data class HarmonyWindowOptions(
    val heightDp: Int,
    val widthDp: Int? = null,
    val bottomMarginDp: Int = 0,
    val transparent: Boolean = false,
    val touchable: Boolean = true,
    val focusable: Boolean = true,
) {
    init {
        require(heightDp > 0 && (widthDp == null || widthDp > 0) && bottomMarginDp >= 0)
    }
}

internal val LocalHarmonyApplicationWindows = staticCompositionLocalOf<HarmonyApplicationWindows?> { null }

/** Mounts content in an Ability-owned child window. */
@Composable
fun ApplicationWindow.HarmonyWindow(
    options: HarmonyWindowOptions,
    onOpen: () -> Unit = {},
    onOpenFailed: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val host = LocalHarmonyApplicationWindows.current
    val currentContent by rememberUpdatedState(content)
    val currentOpen by rememberUpdatedState(onOpen)
    val currentFailure by rememberUpdatedState(onOpenFailed)
    DisposableEffect(this, host, options) {
        val dispose = if (host != null) {
            host.open(this@HarmonyWindow, options, { currentOpen() }, { currentFailure() }) { currentContent() }
        } else {
            currentFailure()
            close()
            null
        }
        onDispose { dispose?.invoke() }
    }
}
