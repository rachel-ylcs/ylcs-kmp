@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.harmony.napi.HarmonyNapi
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value
import platform.harmony.napi.promise
import kotlin.time.Duration.Companion.seconds

internal class HarmonyApplicationWindows(
    private val application: PlatformApplication<*>,
    private val scope: CoroutineScope,
) {
    private var factory: HarmonyWindowFactory? = null
    private val windows = mutableMapOf<String, Window>()
    private var foreground = false

    fun bind(env: napi_env, host: napi_value?) {
        releaseFactory()
        if (host != null) factory = HarmonyWindowFactory(env, host)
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
        }.apply {
            setForeground(foreground)
        }
        val entry = Window(window, surface)
        windows[id] = entry
        entry.opening = scope.launch {
            try {
                val displayed = withTimeoutOrNull(10.seconds) {
                    val windowId = host.open(id, options)
                    surface.setWindowViewport(windowId, IntOffset.Zero)
                    firstFrame.await()
                }
                check(displayed != null) { "The Compose child window did not render a frame" }
                if (windows[id] === entry) onOpen()
            }
            catch (cancelled: CancellationException) {
                throw cancelled
            }
            catch (_: Exception) {
                if (windows[id]?.surface === surface) {
                    onFailure()
                    window.close()
                }
            }
        }
        return {
            entry.opening?.cancel()
            if (windows.remove(id) != null) {
                try { surface.close() }
                finally { host.closeWindow(id) }
            }
        }
    }

    fun releaseFactory() {
        val previous = factory
        factory = null
        val closing = windows.toMap()
        windows.clear()
        try {
            for (window in closing.values) {
                window.opening?.cancel()
                window.surface.close()
                window.window.close()
            }
        }
        finally {
            if (previous != null) {
                try { closing.keys.forEach(previous::closeWindow) }
                finally { previous.close() }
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

private class HarmonyWindowFactory(env: napi_env, host: napi_value) : AutoCloseable {
    private val js = HarmonyNapi(env)
    private val reference = js.retain(host)

    suspend fun open(id: String, options: HarmonyWindowOptions): Int = js.withHandleScope {
        val pending = call(
            resolve(reference), "open", string(id), number(options.widthDp ?: 0), number(options.heightDp),
            number(options.bottomMarginDp), boolean(options.transparent), boolean(options.touchable), boolean(options.focusable),
        )
        promise(pending) { readInt(checkNotNull(it)) }
    }.await()

    fun closeWindow(id: String) {
        js.withHandleScope { call(resolve(reference), "close", string(id)) }
    }

    override fun close() = js.release(reference)
}
