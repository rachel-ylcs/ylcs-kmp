package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class DatabaseTransaction : EventTarget {
    actual val db: Database
    actual val mode: String
    actual val error: JsAny?
    actual fun objectStore(name: String): ObjectStore
    actual fun abort()
    actual fun commit()
}
