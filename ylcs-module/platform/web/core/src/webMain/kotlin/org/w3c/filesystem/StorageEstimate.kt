package org.w3c.filesystem

@OptIn(ExperimentalWasmJsInterop::class)
external interface StorageEstimate : JsAny {
    val usage: Double
    val quota: Double
    val usageDetails: JsAny?
}
