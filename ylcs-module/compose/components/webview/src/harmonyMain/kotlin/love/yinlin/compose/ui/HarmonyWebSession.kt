package love.yinlin.compose.ui

import androidx.compose.ui.geometry.Rect

class HarmonyWebSession internal constructor(
    internal val host: HarmonyWebViewHost,
    internal val id: Int,
    internal val client: HarmonyWebClient
) : HarmonyPlatformView, AutoCloseable {
    internal companion object {
        val Pool = mutableMapOf<Int, HarmonyWebSession>()
    }

    private var config = WebViewConfig()
    private var bounds = Rect.Zero
    private var visibleBounds = Rect.Zero
    val isAttached: Boolean get() = Pool[id] === this

    fun command(name: String, argument: String = "") {
        if (isAttached) host.command(id, name, argument)
    }

    internal fun configure(value: WebViewConfig) {
        config = value
        if (!visibleBounds.isEmpty) updateLayout()
    }

    override fun place(bounds: Rect, visibleBounds: Rect) {
        this.bounds = bounds
        this.visibleBounds = visibleBounds
        updateLayout()
    }

    override fun hide() {
        if (!visibleBounds.isEmpty) place(bounds, Rect.Zero)
    }

    private fun updateLayout() {
        if (isAttached) host.layout(id, bounds, visibleBounds, config)
    }

    override fun close() = host.detach(id)
}
