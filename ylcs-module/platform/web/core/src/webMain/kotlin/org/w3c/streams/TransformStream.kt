package org.w3c.streams

@OptIn(ExperimentalWasmJsInterop::class)
external interface TransformStream : JsAny {
    val readable: ReadableStream
    val writable: WritableStream
}
