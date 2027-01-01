package org.w3c.filesystem

import org.w3c.streams.WritableStream
import kotlin.js.Promise

@OptIn(ExperimentalWasmJsInterop::class)
external interface FileSystemWritableFileStream : WritableStream {
    fun write(data: JsAny): Promise<JsAny?>
    fun seek(position: Double): Promise<JsAny?>
    fun truncate(size: Double): Promise<JsAny?>
    fun close(): Promise<JsAny?>
}
