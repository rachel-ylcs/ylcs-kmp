package org.w3c.streams

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface WritableStreamWriter : JsAny {
    val ready: Promise<JsAny?>
    val closed: Promise<JsAny?>
    fun write(chunk: JsAny? = definedExternally): Promise<JsAny?>
    fun close(): Promise<JsAny?>
    fun abort(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun releaseLock()
}
