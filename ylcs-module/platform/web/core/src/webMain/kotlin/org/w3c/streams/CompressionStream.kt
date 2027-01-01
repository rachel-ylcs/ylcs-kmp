package org.w3c.streams

external class CompressionStream(format: String) : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}
