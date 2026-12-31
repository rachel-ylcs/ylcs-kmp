@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.streams

import kotlin.js.*

external interface ReadableStream : JsAny {
    val locked: Boolean
    fun cancel(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun getReader(): ReadableStreamReader
    fun pipeThrough(transform: TransformStream, options: JsAny = definedExternally): ReadableStream
    fun pipeTo(destination: WritableStream, options: JsAny = definedExternally): Promise<JsAny?>
    fun tee(): JsArray<ReadableStream>
}

external interface ReadableStreamReader : JsAny {
    val closed: Promise<JsAny?>
    fun read(): Promise<StreamReadResult>
    fun cancel(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun releaseLock()
}

external interface StreamReadResult : JsAny {
    val done: Boolean
    val value: JsAny?
}

external interface WritableStream : JsAny {
    val locked: Boolean
    fun abort(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun getWriter(): WritableStreamWriter
}

external interface WritableStreamWriter : JsAny {
    val ready: Promise<JsAny?>
    val closed: Promise<JsAny?>
    fun write(chunk: JsAny? = definedExternally): Promise<JsAny?>
    fun close(): Promise<JsAny?>
    fun abort(reason: JsAny? = definedExternally): Promise<JsAny?>
    fun releaseLock()
}

external interface TransformStream : JsAny {
    val readable: ReadableStream
    val writable: WritableStream
}

external class CompressionStream(format: String) : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}

external class DecompressionStream(format: String) : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}

external class TextEncoderStream : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}

external class TextDecoderStream(label: String = definedExternally, options: JsAny = definedExternally) : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}
