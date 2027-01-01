package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE")
expect abstract class DatabaseRequest<T : JsAny?> : EventTarget {
    val result: T
    val error: JsAny?
    val readyState: String
    val transaction: DatabaseTransaction?
}
