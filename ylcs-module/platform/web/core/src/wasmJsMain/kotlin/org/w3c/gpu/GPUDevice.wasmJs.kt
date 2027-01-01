package org.w3c.gpu

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class GPUDevice : EventTarget {
    actual val queue: JsAny
    actual fun createBuffer(descriptor: JsAny): JsAny
    actual fun createTexture(descriptor: JsAny): JsAny
    actual fun createShaderModule(descriptor: JsAny): JsAny
    actual fun createCommandEncoder(descriptor: JsAny): JsAny
    actual fun destroy()
}
