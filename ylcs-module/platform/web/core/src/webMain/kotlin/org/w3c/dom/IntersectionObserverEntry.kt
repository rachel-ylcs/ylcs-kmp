@file:OptIn(ExperimentalWasmJsInterop::class)
package org.w3c.dom

external interface IntersectionObserverEntry : JsAny {
    val target: Element
    val time: Double
    val isIntersecting: Boolean
    val intersectionRatio: Double
    val boundingClientRect: DOMRect
}
