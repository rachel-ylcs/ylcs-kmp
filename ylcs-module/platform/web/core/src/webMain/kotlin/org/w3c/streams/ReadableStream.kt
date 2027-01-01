package org.w3c.streams

import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface ReadableStream : JsAny {
    val locked: Boolean
    fun cancel(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun getReader(): ReadableStreamReader
    fun pipeThrough(transform: TransformStream, options: JsAny = definedExternally): ReadableStream
    fun pipeTo(destination: WritableStream, options: JsAny = definedExternally): Promise<JsAny?>
    fun tee(): JsArray<ReadableStream>
}
