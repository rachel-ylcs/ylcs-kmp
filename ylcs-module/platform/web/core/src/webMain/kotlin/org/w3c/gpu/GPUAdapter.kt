package org.w3c.gpu

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface GPUAdapter : JsAny {
    fun requestDevice(descriptor: JsAny = definedExternally): Promise<GPUDevice>
    val features: JsAny
    val limits: JsAny
}
