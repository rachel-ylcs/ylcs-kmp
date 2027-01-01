package org.w3c.dom

import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
external interface IndexedDb : JsAny {
    fun open(name: String, version: Double = definedExternally): DatabaseOpenRequest
    fun deleteDatabase(name: String): DatabaseRequest<JsAny?>
    fun databases(): Promise<JsArray<DatabaseInfo>>
}
