package org.w3c.dom

import org.w3c.dom.events.EventTarget

@OptIn(ExperimentalWasmJsInterop::class)
@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE", "CALL_TO_DEFINED_EXTERNALLY_FROM_NON_EXTERNAL_DECLARATION")
expect abstract class Navigation : EventTarget {
    val currentEntry: NavigationEntry?
    val canGoBack: Boolean
    val canGoForward: Boolean
    fun navigate(url: String, options: JsAny = definedExternally): NavigationResult
    fun back(options: JsAny = definedExternally): NavigationResult
    fun forward(options: JsAny = definedExternally): NavigationResult
    fun traverseTo(key: String, options: JsAny = definedExternally): NavigationResult
    fun entries(): JsArray<NavigationEntry>
}
