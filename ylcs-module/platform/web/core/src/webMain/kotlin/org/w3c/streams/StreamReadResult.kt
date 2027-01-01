package org.w3c.streams

@OptIn(ExperimentalWasmJsInterop::class)
external interface StreamReadResult : JsAny {
    val done: Boolean
    val value: JsAny?
}
