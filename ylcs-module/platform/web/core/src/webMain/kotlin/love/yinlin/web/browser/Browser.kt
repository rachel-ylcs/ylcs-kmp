@file:OptIn(ExperimentalWasmJsInterop::class)
@file:Suppress("RedundantNullableReturnType", "UNUSED_PARAMETER")
package love.yinlin.web.browser

import kotlinx.coroutines.await
import love.yinlin.exception.throwSuppressed
import love.yinlin.web.jsGlobal
import love.yinlin.web.member
import org.w3c.dom.*
import org.w3c.fetch.Request
import org.w3c.fetch.Response
import org.w3c.performance.Performance
import org.w3c.workers.CacheStorage
import kotlin.js.*

private fun currentWindow(): Window? = js("typeof window === 'undefined' ? null : window")

private fun fetchRequest(request: Request): Promise<Response> = js("globalThis.fetch(request)")

internal fun stringBody(value: String): JsAny = js("value")

private fun combineSignals(a: AbortSignal, b: AbortSignal): AbortSignal = js("AbortSignal.any([a, b])")

object Browser {
    val global: JsAny get() = jsGlobal
    val window: Window? get() = currentWindow()
    val navigator get() = this["navigator"]?.unsafeCast<Navigator>()
    val document: Document? get() = window?.document
    val indexedDb get() = this["indexedDB"]?.unsafeCast<IndexedDb>()
    val caches get() = this["caches"]?.unsafeCast<CacheStorage>()
    val scheduler get() = this["scheduler"]?.unsafeCast<Scheduler>()
    val navigation get() = this["navigation"]?.unsafeCast<Navigation>()
    val cookieStore get() = this["cookieStore"]?.unsafeCast<CookieStore>()
    val performance get() = this["performance"]?.unsafeCast<Performance>()

    operator fun get(name: String): JsAny? = global.member(name)

    fun supports(name: String): Boolean = this[name] != null

    fun fetch(request: Request): Promise<Response> = fetchRequest(request)

    suspend fun fetch(url: String, block: RequestOptions.() -> Unit = {}): Response {
        val options = RequestOptions().apply(block)
        val controller = AbortController()
        val combined = options.signal?.let { combineSignals(it, controller.signal) } ?: controller.signal

        return throwSuppressed({
            fetch(Request(stringBody(url), options.toJs(combined))).await()
        }, controller::abort)
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    fun request(url: String, block: RequestOptions.() -> Unit = {}): Request = Request(stringBody(url), RequestOptions().apply(block).toJs())
}
