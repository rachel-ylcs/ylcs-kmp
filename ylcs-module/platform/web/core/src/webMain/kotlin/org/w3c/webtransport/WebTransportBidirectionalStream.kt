package org.w3c.webtransport

import org.w3c.streams.ReadableStream
import org.w3c.streams.WritableStream

@OptIn(ExperimentalWasmJsInterop::class)
external interface WebTransportBidirectionalStream : JsAny {
    val readable: ReadableStream
    val writable: WritableStream
}
