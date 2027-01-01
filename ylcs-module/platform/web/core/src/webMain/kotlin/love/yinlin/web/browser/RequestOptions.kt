@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import love.yinlin.lang.then
import love.yinlin.web.jsDictionary
import org.w3c.dom.AbortSignal
import org.w3c.fetch.*
import kotlin.js.*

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

    internal fun toJs(signalOverride: AbortSignal? = signal) = jsDictionary {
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
