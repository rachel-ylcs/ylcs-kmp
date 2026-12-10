package love.yinlin.compose.ui

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import love.yinlin.extension.cleaning
import love.yinlin.platform.harmony.napi.*

fun installHarmonyWebViewHost(scope: HarmonyNapi, exports: ArkValue) = with(scope) {
    export(exports, "bindWebViewHost", 2) { args ->
        val id = readString(args[0])
        check(id !in HarmonyWebViewHost.Pool) { "Unbind the current Harmony WebView host before installing another on $id" }
        val host = HarmonyWebViewHost(this, args[1])
        HarmonyWebViewHost.Pool[id] = host
        null
    }
    export(exports, "unbindWebViewHost", 2) { args ->
        val id = readString(args[0])
        val host = HarmonyWebViewHost.Pool[id]
        if (host != null && host.matches(args[1])) {
            HarmonyWebViewHost.Pool.remove(id)
            host.close()
        }
        null
    }
}

internal class HarmonyWebViewHost(scope: HarmonyNapi, factory: ArkValue) {
    companion object {
        private var nextSessionId = 0

        val Pool = mutableStateMapOf<String, HarmonyWebViewHost>()
    }

    private var reference: ArkReference? = scope.retain(factory)

    fun matches(candidate: ArkValue): Boolean = useFactory { factory -> same(factory, candidate) }

    fun create(url: String, client: HarmonyWebClient): HarmonyWebSession {
        val id = ++nextSessionId
        val session = HarmonyWebSession(this, id, client)
        HarmonyWebSession.Pool[id] = session

        try {
            useFactory { factory ->
                val event = function("webEvent", 5) { args ->
                    if (session.isAttached) client.event(readString(args[0]), readString(args[1]),
                        readInt(args[2]), readBoolean(args[3]), readBoolean(args[4]))
                    null
                }

                call(factory, "create", number(id), string(url), event)
            }
            return session
        }
        catch (failure: Throwable) {
            try {
                session.close()
            }
            catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    fun command(id: Int, name: String, argument: String) {
        useFactory<Unit> { call(it, "command", number(id), string(name), string(argument)) }
    }

    fun layout(id: Int, bounds: Rect, visible: Rect, config: WebViewConfig): Unit = useFactory {
        call(it, "layout", number(id), number(bounds.left.toDouble()), number(bounds.top.toDouble()),
            number(bounds.width.toDouble()), number(bounds.height.toDouble()), number(visible.left.toDouble()),
            number(visible.top.toDouble()), number(visible.width.toDouble()), number(visible.height.toDouble()),
            boolean(config.enableJavaScript), boolean(config.enableJavaScriptOpenWindow), boolean(config.enableDomStorage),
            boolean(config.enableFileAccess), boolean(config.enableContentAccess))
    }

    fun detach(id: Int) {
        if (HarmonyWebSession.Pool.remove(id) == null) return
        if (reference != null) useFactory { call(it, "dispose", number(id)) }
    }

    fun close() {
        val value = reference ?: return
        val attached = HarmonyWebSession.Pool.values.filter { it.host === this }

        cleaning({
            var failure: Throwable? = null
            for (session in attached) {
                try { session.close() }
                catch (error: Throwable) {
                    val previous = failure
                    if (previous == null) failure = error
                    else previous.addSuppressed(error)
                }
            }
            failure?.let { throw it }
        }) {
            reference = null
            value.close()
        }
    }

    private fun <T> useFactory(block: HarmonyNapi.(ArkValue) -> T): T = checkNotNull(reference).withValue(block)
}
