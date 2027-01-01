package org.w3c.streams

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface ReadableStreamReader : JsAny {
    val closed: Promise<JsAny?>
    fun read(): Promise<StreamReadResult>
    fun cancel(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun releaseLock()
}
