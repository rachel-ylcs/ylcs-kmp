@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web

import love.yinlin.lang.jsArrayOf
import kotlin.js.*

/** Marks a promise as handled while preserving its result for callers that await it later. */
fun <T : JsAny?> Promise<T>.observeRejection(): Promise<T> = observe(this)

fun <T : JsAny?> Promise<T>.nullOnDomException(vararg names: String): Promise<T?> = recoverDomException(this, jsArrayOf(*names))

private fun <T : JsAny?> recoverDomException(promise: Promise<T>, names: JsArray<JsAny>): Promise<T?> = js("""
    promise.catch(error => {
        if (names.includes(error && error.name)) return null;
        throw error;
    })
""")

private fun <T : JsAny?> observe(promise: Promise<T>): Promise<T> = js("""
    {
        promise.catch(() => {});
        return promise;
    }
""")
