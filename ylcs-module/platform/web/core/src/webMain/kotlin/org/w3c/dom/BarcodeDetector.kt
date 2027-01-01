package org.w3c.dom

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface BarcodeDetector : JsAny {
    fun detect(source: JsAny): Promise<JsArray<DetectedBarcode>>
}
