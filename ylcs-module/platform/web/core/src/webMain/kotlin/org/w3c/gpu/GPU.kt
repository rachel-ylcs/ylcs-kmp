@file:OptIn(ExperimentalWasmJsInterop::class)
package org.w3c.gpu

import kotlin.js.*

external interface GPU : JsAny {
    fun requestAdapter(options: JsAny = definedExternally): Promise<GPUAdapter?>
    fun getPreferredCanvasFormat(): String
}
