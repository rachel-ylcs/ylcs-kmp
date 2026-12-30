@file:OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)

package love.yinlin.foundation.compression

import kotlinx.cinterop.*

internal actual fun platformDeflateEncoder(): RawDeflateEngine? = NativeDeflateEngine(encode = true)

internal actual fun platformDeflateDecoder(inputSize: Int?): RawDeflateEngine? = NativeDeflateEngine(encode = false)

internal actual val hasPlatformDeflate: Boolean = true

private class NativeDeflateEngine(private val encode: Boolean) : RawDeflateEngine {
    private val buffer = ByteArray(8192)
    private val stream = nativeHeap.alloc<ZlibStream>().apply {
        zalloc = null
        zfree = null
        opaque = null
        next_in = null
        avail_in = 0u
    }
    override var finished: Boolean = false
        private set

    init {
        val status = initializeZlib(stream.ptr, encode)
        if (status != Z_OK) {
            nativeHeap.free(stream.rawPtr)
            error("Could not initialize zlib: $status")
        }
    }

    override fun process(data: ByteArray, start: Int, end: Int, destination: CompressionOutput?, write: (ByteArray, Int) -> Unit, flush: DeflateFlush): Int {
        val mode = when (flush) {
            DeflateFlush.NONE -> Z_NO_FLUSH
            DeflateFlush.SYNC -> Z_SYNC_FLUSH
            DeflateFlush.FINISH -> Z_FINISH
        }
        return data.usePinned { input ->
            stream.next_in = if (start < end) input.addressOf(start).reinterpret() else null
            stream.avail_in = (end - start).convert()
            try {
                do {
                    var status = Z_OK
                    val full = writeDeflateOutput(buffer, destination, write) { bytes, offset, space ->
                        bytes.usePinned { target ->
                            stream.next_out = target.addressOf(offset).reinterpret()
                            stream.avail_out = space.convert()
                            try {
                                status = processZlib(stream.ptr, mode, encode)
                            }
                            finally {
                                stream.next_out = null
                            }
                        }
                        finished = status == Z_STREAM_END
                        when (status) {
                            Z_OK, Z_STREAM_END, Z_BUF_ERROR -> Unit
                            Z_DATA_ERROR, Z_NEED_DICT -> throw CompressionInvalidDataException("Invalid Deflate data")
                            else -> error("zlib operation failed: $status")
                        }
                        space - stream.avail_out.toInt()
                    }
                } while (!finished && status != Z_BUF_ERROR && (stream.avail_in != 0u || full))
                end - start - stream.avail_in.toInt()
            }
            finally {
                stream.next_in = null
            }
        }
    }

    override fun close() {
        closeZlib(stream.ptr, encode)
        nativeHeap.free(stream.rawPtr)
    }
}
