package org.w3c.dom

import org.w3c.dom.events.EventTarget
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class CookieStore : EventTarget {
    actual fun get(name: String): Promise<Cookie?>
    actual fun getAll(options: JsAny): Promise<JsArray<Cookie>>
    actual fun set(name: String, value: String): Promise<JsAny?>
    actual fun delete(name: String): Promise<JsAny?>
}
