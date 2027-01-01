package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE", "CALL_TO_DEFINED_EXTERNALLY_FROM_NON_EXTERNAL_DECLARATION")
expect abstract class Database : EventTarget {
    val name: String
    val version: Double
    fun createObjectStore(name: String, options: JsAny = definedExternally): ObjectStore
    fun deleteObjectStore(name: String)
    fun transaction(stores: JsAny, mode: String = definedExternally, options: JsAny = definedExternally): DatabaseTransaction
    fun transaction(store: String, mode: String = definedExternally, options: JsAny = definedExternally): DatabaseTransaction
    fun close()
}
