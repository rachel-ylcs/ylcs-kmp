package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE", "CALL_TO_DEFINED_EXTERNALLY_FROM_NON_EXTERNAL_DECLARATION")
expect abstract class CookieStore : EventTarget {
    fun get(name: String): Promise<Cookie?>
    fun getAll(options: JsAny = definedExternally): Promise<JsArray<Cookie>>
    fun set(name: String, value: String): Promise<JsAny?>
    fun delete(name: String): Promise<JsAny?>
}
