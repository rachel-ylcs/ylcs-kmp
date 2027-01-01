package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external interface DetectedBarcode : JsAny {
    val rawValue: String
}
