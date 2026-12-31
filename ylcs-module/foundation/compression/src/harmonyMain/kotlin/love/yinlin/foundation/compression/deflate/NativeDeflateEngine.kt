@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression.deflate

import kotlinx.cinterop.*
import love.yinlin.exception.cleaning
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionOutput
import platform.harmony.zlib.*

internal class NativeDeflateEngine(private val encode: Boolean) : RawDeflateEngine() {
    private val buffer = ByteArray(8192)
    private val stream = nativeHeap.alloc<z_stream>().apply {
        zalloc = null
        zfree = null
        opaque = null
        next_in = null
        avail_in = 0u
    }
    override var finished: Boolean = false
        private set

    init {
        val size = sizeOf<z_stream>().toInt()
        val version = zlibVersion()
        val status = if (encode) deflateInit2_(stream.ptr, Z_BEST_SPEED, Z_DEFLATED, -15, 8, Z_DEFAULT_STRATEGY, version, size)
        else inflateInit2_(stream.ptr, -15, version, size)

        if (status != Z_OK) {
            nativeHeap.free(stream.rawPtr)
            error("Could not initialize zlib: $status")
        }
    }

    override fun process(data: ByteArray, start: Int, end: Int, destination: CompressionOutput?, write: (ByteArray, Int) -> Unit, flush: Deflate.Flush): Int {
        val mode = when (flush) {
            Deflate.Flush.NONE -> Z_NO_FLUSH
            Deflate.Flush.SYNC -> Z_SYNC_FLUSH
            Deflate.Flush.FINISH -> Z_FINISH
        }

        return data.usePinned { input ->
            stream.next_in = if (start < end) input.addressOf(start).reinterpret() else null
            stream.avail_in = (end - start).convert()

            cleaning({
                do {
                    var status = Z_OK
                    val full = writeDeflateOutput(buffer, destination, write) { bytes, offset, space ->
                        bytes.usePinned { target ->
                            stream.next_out = target.addressOf(offset).reinterpret()
                            stream.avail_out = space.convert()
                            cleaning({
                                status = if (encode) deflate(stream.ptr, mode) else inflate(stream.ptr, mode)
                            }) {
                                stream.next_out = null
                            }
                        }
                        finished = status == Z_STREAM_END

                        when (status) {
                            Z_OK, Z_STREAM_END, Z_BUF_ERROR -> Unit
                            Z_DATA_ERROR, Z_NEED_DICT -> throw CompressionException.InvalidData("Invalid Deflate data")
                            else -> error("zlib operation failed: $status")
                        }
                        space - stream.avail_out.toInt()
                    }
                } while (!finished && status != Z_BUF_ERROR && (stream.avail_in != 0u || full))

                end - start - stream.avail_in.toInt()
            }) {
                stream.next_in = null
            }
        }
    }

    override fun close() {
        if (encode) deflateEnd(stream.ptr) else inflateEnd(stream.ptr)
        nativeHeap.free(stream.rawPtr)
    }
}
