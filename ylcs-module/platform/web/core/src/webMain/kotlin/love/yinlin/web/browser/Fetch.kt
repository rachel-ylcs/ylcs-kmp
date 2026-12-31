@file:OptIn(ExperimentalWasmJsInterop::class)

package love.yinlin.web.browser

import kotlinx.coroutines.await
import love.yinlin.exception.throwSuppressed
import love.yinlin.lang.then
import love.yinlin.web.jsDictionary
import org.w3c.dom.AbortController
import org.w3c.dom.AbortSignal
import org.w3c.fetch.*
import kotlin.js.*

@DslMarker
annotation class RequestDsl

@RequestDsl
class RequestOptions internal constructor() {
    var method: String? = null
    var credentials: String? = null
    var cache: String? = null
    var mode: String? = null
    var redirect: String? = null
    var referrerPolicy: String? = null
    var signal: AbortSignal? = null

    private var body: JsAny? = null
    private var headers: Headers? = null

    fun body(value: JsAny?) { body = value }
    fun body(value: String) { body = stringBody(value) }

    fun headers(block: Headers.() -> Unit) {
        val current = headers ?: Headers().also { headers = it }
        current.block()
    }

    internal fun toJs(signalOverride: AbortSignal? = signal): RequestInit = jsDictionary {
        method?.then { this["method"] = it }
        credentials?.then { this["credentials"] = it }
        cache?.then { this["cache"] = it }
        mode?.then { this["mode"] = it }
        redirect?.then { this["redirect"] = it }
        referrerPolicy?.then { this["referrerPolicy"] = it }
        signalOverride?.then { this["signal"] = it }
        body?.then { this["body"] = it }
        headers?.then { this["headers"] = it }
    }.unsafeCast<RequestInit>()
}

fun request(url: String, block: RequestOptions.() -> Unit = {}): Request =
    Request(stringBody(url), RequestOptions().apply(block).toJs())

fun Browser.fetch(request: Request): Promise<Response> = fetchRequest(request)

/**
 * Cancels the pending fetch with the coroutine. Once headers arrive, the caller owns the
 * response body and can cancel its stream or use a signal in request options.
 */
suspend fun Browser.fetch(url: String, block: RequestOptions.() -> Unit = {}): Response {
    val options = RequestOptions().apply(block)
    val controller = AbortController()
    val combined = options.signal?.let { combineSignals(it, controller.signal) } ?: controller.signal
    return throwSuppressed({
        fetch(Request(stringBody(url), options.toJs(combined))).await()
    }) { controller.abort() }
}

private fun fetchRequest(request: Request): Promise<Response> = js("globalThis.fetch(request)")
private fun stringBody(value: String): JsAny = js("value")
private fun combineSignals(a: AbortSignal, b: AbortSignal): AbortSignal = js("AbortSignal.any([a, b])")
