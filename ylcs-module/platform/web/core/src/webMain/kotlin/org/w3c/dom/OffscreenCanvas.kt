package org.w3c.dom

import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
external class OffscreenCanvas(width: Int, height: Int) : JsAny {
    var width: Int
    var height: Int
    fun getContext(contextId: String, options: JsAny = definedExternally): JsAny?
    fun transferToImageBitmap(): ImageBitmap
}
