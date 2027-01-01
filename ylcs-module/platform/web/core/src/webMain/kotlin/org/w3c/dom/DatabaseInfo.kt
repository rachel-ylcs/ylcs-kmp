package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external interface DatabaseInfo : JsAny {
    val name: String
    val version: Double
}
