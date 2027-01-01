package org.w3c.webtransport

import org.w3c.streams.ReadableStream
import org.w3c.streams.WritableStream

@OptIn(ExperimentalWasmJsInterop::class)
external interface WebTransportDatagrams : JsAny {
    val readable: ReadableStream
    val writable: WritableStream
    val maxDatagramSize: Int
}
