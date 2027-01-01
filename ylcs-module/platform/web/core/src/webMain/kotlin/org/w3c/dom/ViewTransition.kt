package org.w3c.dom

import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
external interface ViewTransition : JsAny {
    val ready: Promise<JsAny?>
    val finished: Promise<JsAny?>
    val updateCallbackDone: Promise<JsAny?>
    fun skipTransition()
}
