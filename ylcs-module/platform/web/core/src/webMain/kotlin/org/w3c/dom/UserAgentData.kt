package org.w3c.dom

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface UserAgentData : JsAny {
    val platform: String
    fun getHighEntropyValues(hints: JsArray<JsAny>): Promise<JsAny>
}
