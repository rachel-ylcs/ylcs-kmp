@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import love.yinlin.extension.catchingError
import love.yinlin.extension.cleaning
import love.yinlin.extension.then
import love.yinlin.platform.harmony.napi.HarmonyNapi
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.promise
import kotlin.time.Duration.Companion.seconds

internal class HarmonyApplicationWindows(
    private val application: PlatformApplication<*>,
    private val scope: CoroutineScope,
) {
    private var factory: HarmonyWindowFactory? = null
    private val windows = mutableMapOf<String, Window>()
    private var foreground = false

    fun bind(scope: HarmonyNapi, host: ArkValue?) {
        releaseFactory()
        if (host != null) factory = HarmonyWindowFactory(scope, host)
    }

    fun surface(id: String): HarmonyComposeSurface? = windows[id]?.surface

    fun setForeground(value: Boolean) {
        foreground = value
        windows.values.forEach { it.surface.setForeground(value) }
    }

    fun closeBySystem(id: String) {
        windows[id]?.window?.close()
    }

    fun dispatchBack(id: String): Boolean {
        val entry = windows[id] ?: return false
        if (!entry.surface.dispatchBack()) entry.window.close()
        return true
    }

    fun open(
        window: ApplicationWindow,
        options: HarmonyWindowOptions,
        onOpen: () -> Unit,
        onFailure: () -> Unit,
        content: @Composable () -> Unit,
    ): () -> Unit {
        val host = factory
        if (host == null) {
            onFailure()
            window.close()
            return {}
        }

        val id = "$ComponentPrefix${++nextId}"
        val firstFrame = CompletableDeferred<Unit>()

        val surface = HarmonyComposeSurface(
            context = { application },
            transparent = options.transparent,
            onFramePresented = { firstFrame.complete(Unit) },
        ) {
            CompositionLocalProvider(LocalHarmonyApplicationWindows provides this) { content() }
        }

        surface.setForeground(foreground)

        val entry = Window(window, surface)
        windows[id] = entry

        entry.opening = scope.launch {
            catchingError {
                val displayed = withTimeoutOrNull(10.seconds) {
                    val windowId = host.open(id, options)
                    surface.setWindowViewport(windowId, IntOffset.Zero)
                    firstFrame.await()
                }
                check(displayed != null) { "The Compose child window did not render a frame" }
                if (windows[id] === entry) onOpen()
            }?.then {
                if (windows[id]?.surface === surface) {
                    onFailure()
                    window.close()
                }
            }
        }

        return {
            entry.opening?.cancel()
            if (windows.remove(id) != null) {
                cleaning(surface::close) {
                    host.closeWindow(id)
                }
            }
        }
    }

    fun releaseFactory() {
        val previous = factory
        factory = null
        val closing = windows.toMap()
        windows.clear()

        cleaning({
            for (window in closing.values) {
                window.opening?.cancel()
                window.surface.close()
                window.window.close()
            }
        }) {
            if (previous != null) {
                cleaning({
                    closing.keys.forEach(previous::closeWindow)
                }, previous::close)
            }
        }
    }

    private class Window(val window: ApplicationWindow, val surface: HarmonyComposeSurface) {
        var opening: Job? = null
    }

    companion object {
        const val ComponentPrefix = "rachel-compose-window-"
        private var nextId = 0L
    }
}
