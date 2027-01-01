package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external class ResizeObserver(callback: (JsArray<ResizeObserverEntry>, ResizeObserver) -> Unit) : JsAny {
    fun observe(target: Element, options: JsAny = definedExternally)
    fun unobserve(target: Element)
    fun disconnect()
}
