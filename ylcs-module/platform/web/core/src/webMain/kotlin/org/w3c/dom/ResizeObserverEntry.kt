package org.w3c.dom

@OptIn(ExperimentalWasmJsInterop::class)
external interface ResizeObserverEntry : JsAny {
    val target: Element
    val contentRect: DOMRect
}
