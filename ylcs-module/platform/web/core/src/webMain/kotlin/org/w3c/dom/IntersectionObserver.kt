package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external class IntersectionObserver(callback: (JsArray<IntersectionObserverEntry>, IntersectionObserver) -> Unit, options: JsAny = definedExternally) : JsAny {
    fun observe(target: Element)
    fun unobserve(target: Element)
    fun disconnect()
    fun takeRecords(): JsArray<IntersectionObserverEntry>
}
