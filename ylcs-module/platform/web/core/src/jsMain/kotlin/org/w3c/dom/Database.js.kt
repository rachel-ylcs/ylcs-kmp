package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class Database : EventTarget {
    actual val name: String
    actual val version: Double
    actual fun createObjectStore(name: String, options: JsAny): ObjectStore
    actual fun deleteObjectStore(name: String)
    actual fun transaction(stores: JsAny, mode: String, options: JsAny): DatabaseTransaction
    actual fun transaction(store: String, mode: String, options: JsAny): DatabaseTransaction
    actual fun close()
}
