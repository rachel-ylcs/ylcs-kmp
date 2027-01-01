package org.w3c.streams

external class DecompressionStream(format: String) : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}
