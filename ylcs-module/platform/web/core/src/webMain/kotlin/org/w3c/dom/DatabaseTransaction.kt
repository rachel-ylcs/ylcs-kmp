package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE")
expect abstract class DatabaseTransaction : EventTarget {
    val db: Database
    val mode: String
    val error: JsAny?
    fun objectStore(name: String): ObjectStore
    fun abort()
    fun commit()
}
