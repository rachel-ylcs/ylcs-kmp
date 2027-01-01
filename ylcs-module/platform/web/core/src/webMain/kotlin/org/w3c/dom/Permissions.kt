package org.w3c.dom

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface Permissions : JsAny {
    fun query(descriptor: JsAny): Promise<PermissionStatus>
}
