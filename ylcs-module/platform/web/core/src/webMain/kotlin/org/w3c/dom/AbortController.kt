package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external class AbortController : JsAny {
    val signal: AbortSignal
    fun abort(reason: JsAny? = definedExternally)
}
