package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external interface Cookie : JsAny {
    val name: String
    val value: String
}
