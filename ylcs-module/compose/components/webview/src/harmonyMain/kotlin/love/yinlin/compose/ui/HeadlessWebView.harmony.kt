package love.yinlin.compose.ui

import androidx.compose.runtime.Stable
import love.yinlin.coroutines.Coroutines
import love.yinlin.foundation.PlatformContext

@Stable
actual abstract class HeadlessWebView actual constructor(context: PlatformContext) {
    private var session: HarmonyWebSession? = null
    private var destroyed = false
    private val client = object : HarmonyWebClient {
        override fun intercept(url: String, response: String?): Boolean =
            if (destroyed) false
            else if (response == null) onUrlIntercepted(url)
            else onRequestIntercepted(url, response)
    }

    actual fun load(url: String) = Coroutines.dispatchUI {
        if (!destroyed) {
            val active = session
            if (active == null || !active.isAttached) {
                val host = checkNotNull(harmonyWebHost.value) { "Install an ArkUI WebView host before loading a headless page" }
                session = host.create(url, client, headless = true)
            }
            else active.command("load", url)
        }
    }

    actual fun destroy() = Coroutines.dispatchUI {
        destroyed = true
        val active = session
        session = null
        active?.close()
    }

    actual abstract fun onUrlIntercepted(url: String): Boolean
    actual abstract fun onRequestIntercepted(url: String, response: String): Boolean
}
