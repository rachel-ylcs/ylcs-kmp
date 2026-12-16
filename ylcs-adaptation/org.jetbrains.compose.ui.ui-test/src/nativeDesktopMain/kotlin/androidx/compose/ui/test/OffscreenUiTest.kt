package androidx.compose.ui.test

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

// The offscreen scene and the test scheduler run on the test thread.
internal actual fun <T> runOnUiThread(action: () -> T): T = action()

internal actual fun isOnUiThread(): Boolean = true

internal actual fun sleep(timeMillis: Long) {
    runBlocking { delay(timeMillis) }
}

@OptIn(ExperimentalTestApi::class)
internal actual fun SemanticsNodeInteraction.performClickImpl(): SemanticsNodeInteraction = performTouchInput { click() }
