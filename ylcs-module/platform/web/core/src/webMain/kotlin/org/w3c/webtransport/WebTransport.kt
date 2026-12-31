@file:OptIn(ExperimentalWasmJsInterop::class)

package org.w3c.webtransport

import org.w3c.streams.ReadableStream
import org.w3c.streams.WritableStream
import kotlin.js.*

external class WebTransport(url: String, options: JsAny = definedExternally) : JsAny {
    val ready: Promise<JsAny?>
    val closed: Promise<JsAny?>
    val incomingBidirectionalStreams: ReadableStream
    val incomingUnidirectionalStreams: ReadableStream
    val datagrams: WebTransportDatagrams
    fun createBidirectionalStream(options: JsAny = definedExternally): Promise<WebTransportBidirectionalStream>
    fun createUnidirectionalStream(options: JsAny = definedExternally): Promise<WritableStream>
    fun close(closeInfo: JsAny = definedExternally)
}

external interface WebTransportDatagrams : JsAny {
    val readable: ReadableStream
    val writable: WritableStream
    val maxDatagramSize: Int
}

external interface WebTransportBidirectionalStream : JsAny {
    val readable: ReadableStream
    val writable: WritableStream
}
