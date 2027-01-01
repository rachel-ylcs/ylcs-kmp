package org.w3c.streams

external class TextEncoderStream : TransformStream {
    override val readable: ReadableStream
    override val writable: WritableStream
}
