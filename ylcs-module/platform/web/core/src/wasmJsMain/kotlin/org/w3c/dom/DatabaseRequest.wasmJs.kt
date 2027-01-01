package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class DatabaseRequest<T : JsAny?> : EventTarget {
    actual val result: T
    actual val error: JsAny?
    actual val readyState: String
    actual val transaction: DatabaseTransaction?
}
