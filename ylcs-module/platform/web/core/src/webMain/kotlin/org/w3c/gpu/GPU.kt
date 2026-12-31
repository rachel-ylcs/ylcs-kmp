@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.gpu

import org.w3c.dom.events.EventTarget
import kotlin.js.*

external interface GPU : JsAny {
    fun requestAdapter(options: JsAny = definedExternally): Promise<GPUAdapter?>
    fun getPreferredCanvasFormat(): String
}

external interface GPUAdapter : JsAny {
    fun requestDevice(descriptor: JsAny = definedExternally): Promise<GPUDevice>
    val features: JsAny
    val limits: JsAny
}

external abstract class GPUDevice : EventTarget {
    val queue: JsAny
    fun createBuffer(descriptor: JsAny): JsAny
    fun createTexture(descriptor: JsAny): JsAny
    fun createShaderModule(descriptor: JsAny): JsAny
    fun createCommandEncoder(descriptor: JsAny = definedExternally): JsAny
    fun destroy()
}
