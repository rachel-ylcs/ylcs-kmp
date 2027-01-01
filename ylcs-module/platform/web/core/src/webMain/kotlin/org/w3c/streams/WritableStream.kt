package org.w3c.streams

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface WritableStream : JsAny {
    val locked: Boolean
    fun abort(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun getWriter(): WritableStreamWriter
}
