@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.dom.url

import kotlin.js.*

external class URLPattern(input: JsAny = definedExternally, baseURL: String = definedExternally, options: JsAny = definedExternally) : JsAny {
    val protocol: String
    val hostname: String
    val pathname: String
    fun test(input: String, baseURL: String = definedExternally): Boolean
    fun exec(input: String, baseURL: String = definedExternally): JsAny?
}
