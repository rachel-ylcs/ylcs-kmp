package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE")
expect abstract class NavigationEntry : EventTarget {
    val key: String
    val id: String
    val url: String?
    val index: Int
    val sameDocument: Boolean
    fun getState(): JsAny?
}
