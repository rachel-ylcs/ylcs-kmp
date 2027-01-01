package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
actual abstract external class Navigation : EventTarget {
    actual val currentEntry: NavigationEntry?
    actual val canGoBack: Boolean
    actual val canGoForward: Boolean
    actual fun navigate(url: String, options: JsAny): NavigationResult
    actual fun back(options: JsAny): NavigationResult
    actual fun forward(options: JsAny): NavigationResult
    actual fun traverseTo(key: String, options: JsAny): NavigationResult
    actual fun entries(): JsArray<NavigationEntry>
}
