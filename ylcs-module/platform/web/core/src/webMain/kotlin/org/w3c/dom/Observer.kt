@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.dom

import kotlin.js.*

external class ResizeObserver(callback: (JsArray<ResizeObserverEntry>, ResizeObserver) -> Unit) : JsAny {
    fun observe(target: Element, options: JsAny = definedExternally)
    fun unobserve(target: Element)
    fun disconnect()
}

external interface ResizeObserverEntry : JsAny {
    val target: Element
    val contentRect: DOMRect
}

external class IntersectionObserver(callback: (JsArray<IntersectionObserverEntry>, IntersectionObserver) -> Unit, options: JsAny = definedExternally) : JsAny {
    fun observe(target: Element)
    fun unobserve(target: Element)
    fun disconnect()
    fun takeRecords(): JsArray<IntersectionObserverEntry>
}

external interface IntersectionObserverEntry : JsAny {
    val target: Element
    val time: Double
    val isIntersecting: Boolean
    val intersectionRatio: Double
    val boundingClientRect: DOMRect
}
