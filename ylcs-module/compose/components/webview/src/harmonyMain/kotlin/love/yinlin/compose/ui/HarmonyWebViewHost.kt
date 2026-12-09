@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package love.yinlin.compose.ui

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import kotlinx.cinterop.*
import love.yinlin.extension.cleaning
import platform.harmony.napi.*

/** Exposes the ArkUI Web overlay binding on the application's Node-API module. */
@ExperimentalForeignApi
fun installHarmonyWebViewHost(env: napi_env, exports: napi_value) {
    val js = HarmonyNapi(env)
    js.put(exports, "bindWebViewHost", js.value { napi_create_function(env, "bindWebViewHost", 15UL, bindWebViewHost, null, it) })
    js.put(exports, "unbindWebViewHost", js.value { napi_create_function(env, "unbindWebViewHost", 17UL, unbindWebViewHost, null, it) })
}

internal val harmonyWebHosts = mutableStateMapOf<String, HarmonyWebViewHost>()
internal var headlessWebHost: HarmonyWebViewHost? = null
    private set
private val sessions = mutableMapOf<Int, HarmonyWebSession>()
private var nextSessionId = 0

internal class HarmonyWebViewHost(private val env: napi_env, factory: napi_value) {
    private val js = HarmonyNapi(env)
    private var reference: napi_ref? = js.retain(factory)

    fun matches(candidate: napi_value): Boolean = useFactory { factory ->
        memScoped {
            val equal = alloc<BooleanVar>()
            checkStatus(napi_strict_equals(env, factory, candidate, equal.ptr))
            equal.value
        }
    }

    fun create(url: String, client: HarmonyWebClient, headless: Boolean = false): HarmonyWebSession {
        val id = ++nextSessionId
        val session = HarmonyWebSession(this, id, client)
        sessions[id] = session
        try {
            useFactory { factory ->
                val event = value { napi_create_function(env, "webEvent", 8UL, webEvent, id.toLong().toCPointer<ByteVar>(), it) }
                val intercept = value { napi_create_function(env, "intercept", 9UL, webIntercept, id.toLong().toCPointer<ByteVar>(), it) }
                call(factory, "create", number(id), string(url), boolean(headless), event, intercept)
            }
            return session
        }
        catch (failure: Throwable) {
            try { session.close() }
            catch (cleanup: Throwable) { failure.addSuppressed(cleanup) }
            throw failure
        }
    }

    fun command(id: Int, name: String, argument: String) = useFactory { call(it, "command", number(id), string(name), string(argument)) }

    fun layout(id: Int, bounds: Rect, visible: Rect, config: WebViewConfig) = useFactory {
        call(it, "layout", number(id), number(bounds.left.toDouble()), number(bounds.top.toDouble()),
            number(bounds.width.toDouble()), number(bounds.height.toDouble()), number(visible.left.toDouble()),
            number(visible.top.toDouble()), number(visible.width.toDouble()), number(visible.height.toDouble()),
            boolean(config.enableJavaScript), boolean(config.enableJavaScriptOpenWindow), boolean(config.enableDomStorage),
            boolean(config.enableFileAccess), boolean(config.enableContentAccess))
    }

    fun detach(id: Int) {
        if (sessions.remove(id) == null) return
        if (reference != null) useFactory { call(it, "dispose", number(id)) }
    }

    fun close() {
        val value = reference ?: return
        val attached = sessions.values.filter { it.host === this }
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
            js.release(value)
        }
    }

    private fun <T> useFactory(block: HarmonyNapi.(napi_value) -> T): T {
        check(napiIsMainThread())
        val retained = checkNotNull(reference)
        return js.withHandleScope { block(resolve(retained)) }
    }
}

class HarmonyWebSession internal constructor(internal val host: HarmonyWebViewHost, internal val id: Int, internal val client: HarmonyWebClient) : HarmonyPlatformView, AutoCloseable {
    private var config = WebViewConfig()
    private var bounds = Rect.Zero
    private var visibleBounds = Rect.Zero
    val isAttached: Boolean get() = sessions[id] === this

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

internal interface HarmonyWebClient {
    fun event(kind: String, value: String, code: Int, back: Boolean, forward: Boolean) {}
    fun intercept(url: String, response: String?): Boolean = false
}

private val bindWebViewHost = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    callback(env, info, 3) { args, _ ->
        val id = readString(checkNotNull(args[0]))
        check(id !in harmonyWebHosts) { "Unbind the current Harmony WebView host before installing another on $id" }
        val isMainWindow = readBoolean(checkNotNull(args[2]))
        check(!isMainWindow || headlessWebHost == null) { "A main Harmony WebView host is already bound" }
        val host = HarmonyWebViewHost(this.env, checkNotNull(args[1]))
        harmonyWebHosts[id] = host
        if (isMainWindow) headlessWebHost = host
        null
    }
}

private val unbindWebViewHost = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    callback(env, info, 2) { args, _ ->
        val id = readString(checkNotNull(args[0]))
        val host = harmonyWebHosts[id]
        if (host != null && host.matches(checkNotNull(args[1]))) {
            harmonyWebHosts.remove(id)
            if (headlessWebHost === host) headlessWebHost = null
            host.close()
        }
        null
    }
}

private val webEvent = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    callback(env, info, 5) { args, id ->
        sessions[id]?.client?.event(readString(checkNotNull(args[0])), readString(checkNotNull(args[1])),
            readInt(checkNotNull(args[2])), readBoolean(checkNotNull(args[3])), readBoolean(checkNotNull(args[4])))
        null
    }
}

private val webIntercept = staticCFunction { env: napi_env?, info: napi_callback_info? ->
    callback(env, info, 3) { args, id ->
        val response = if (readBoolean(checkNotNull(args[0]))) readString(checkNotNull(args[2])) else null
        boolean(sessions[id]?.client?.intercept(readString(checkNotNull(args[1])), response) == true)
    }
}

private inline fun callback(
    env: napi_env?, info: napi_callback_info?, arity: Int,
    body: HarmonyNapi.(CArrayPointer<napi_valueVar>, Int) -> napi_value?,
): napi_value? = try {
    memScoped {
        val js = HarmonyNapi(checkNotNull(env))
        val count = alloc<ULongVar> { value = arity.toULong() }
        val args = allocArray<napi_valueVar>(arity)
        val data = alloc<COpaquePointerVar>()
        js.checkStatus(napi_get_cb_info(env, info, count.ptr, args, null, data.ptr))
        require(count.value == arity.toULong())
        js.body(args, data.value.rawValue.toLong().toInt())
    }
}
catch (failure: Throwable) {
    napi_throw_error(env, null, failure.message ?: "Harmony WebView callback failed")
    null
}
