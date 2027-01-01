package org.w3c.dom

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface NavigationResult : JsAny {
    val committed: Promise<NavigationEntry>
    val finished: Promise<NavigationEntry>
}
