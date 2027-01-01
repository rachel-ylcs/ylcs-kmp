package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class NavigationEntry : EventTarget {
    actual val key: String
    actual val id: String
    actual val url: String?
    actual val index: Int
    actual val sameDocument: Boolean
    actual fun getState(): JsAny?
}
