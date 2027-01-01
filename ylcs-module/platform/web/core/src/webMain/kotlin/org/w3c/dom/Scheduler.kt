package org.w3c.dom

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface Scheduler : JsAny {
    fun postTask(action: () -> JsAny?, options: JsAny = definedExternally): Promise<JsAny?>
}
