package org.w3c.streams

import kotlin.js.*

@OptIn(ExperimentalWasmJsInterop::class)
external class TextDecoderStream(label: String = definedExternally, options: JsAny = definedExternally) : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}
