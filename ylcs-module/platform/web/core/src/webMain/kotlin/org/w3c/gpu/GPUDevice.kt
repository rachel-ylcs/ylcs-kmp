package org.w3c.gpu

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE", "CALL_TO_DEFINED_EXTERNALLY_FROM_NON_EXTERNAL_DECLARATION")
expect abstract class GPUDevice : EventTarget {
    val queue: JsAny
    fun createBuffer(descriptor: JsAny): JsAny
    fun createTexture(descriptor: JsAny): JsAny
    fun createShaderModule(descriptor: JsAny): JsAny
    fun createCommandEncoder(descriptor: JsAny = definedExternally): JsAny
    fun destroy()
}
