@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.dom

import kotlin.js.*

external interface ViewTransition : JsAny {
    val ready: Promise<JsAny?>
    val finished: Promise<JsAny?>
    val updateCallbackDone: Promise<JsAny?>
    fun skipTransition()
}
