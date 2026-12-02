package org.jetbrains.skiko

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PixelGeometry

/** An embedded layer. The OpenHarmony host owns the window and the surface lifecycle. */
actual open class SkiaLayer {
    private val scope = CoroutineScope(Dispatchers.Main)
    private var queued: Job? = null
    private var surface: HarmonySkiaSurface? = null
    private var width = 0
    private var height = 0
    private var preference = GraphicsApi.UNKNOWN

    actual var renderApi: GraphicsApi
        get() = surface?.renderApi ?: preference
        set(value) {
            check(surface == null) { "Select the graphics API before attaching the layer" }
            preference = value
        }

    actual val contentScale: Float
        get() = surface?.contentScale ?: 1f
    actual val pixelGeometry: PixelGeometry = PixelGeometry.UNKNOWN
    actual var fullscreen: Boolean
        get() = false
        set(value) { require(!value) { "The ArkUI host controls fullscreen mode" } }
    actual val component: Any?
        get() = surface
    actual var renderDelegate: SkikoRenderDelegate? = null
    var onFramePresented: (() -> Unit)? = null

    actual fun attachTo(container: Any) {
        val next = container as? HarmonySkiaSurface ?: error("Expected an OpenHarmony Skia surface")
        check(preference == GraphicsApi.UNKNOWN || next.renderApi == preference)
        detach()
        surface = next
    }

    fun resize(width: Int, height: Int) {
        require(width >= 0 && height >= 0)
        this.width = width
        this.height = height
        needRender()
    }

    actual fun detach() {
        queued?.cancel()
        queued = null
        surface = null
    }

    actual fun needRender(throttledToVsync: Boolean) {
        if (queued != null || width == 0 || height == 0 || surface == null) return
        queued = scope.launch {
            if (throttledToVsync) awaitHarmonyVsync()
            queued = null
            surface?.let {
                it.render(width, height, ::draw)
                onFramePresented?.invoke()
            }
        }
    }

    @Deprecated("Use needRender() instead", ReplaceWith("needRender()"))
    actual fun needRedraw() = needRender()

    internal actual fun draw(canvas: Canvas) {
        renderDelegate?.onRender(canvas, width, height, currentNanoTime())
    }
}

actual val currentSystemTheme: SystemTheme = SystemTheme.UNKNOWN
