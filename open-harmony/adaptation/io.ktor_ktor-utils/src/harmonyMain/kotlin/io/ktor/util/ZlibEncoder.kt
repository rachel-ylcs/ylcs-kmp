package io.ktor.util

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.attachWriterJob
import io.ktor.utils.io.peek
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.reader
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.EOFException
import kotlinx.io.IOException
import platform.harmony.zlib.Z_BUF_ERROR
import platform.harmony.zlib.Z_FINISH
import platform.harmony.zlib.Z_NO_FLUSH
import platform.harmony.zlib.Z_OK
import platform.harmony.zlib.Z_STREAM_END
import platform.harmony.zlib.Z_SYNC_FLUSH
import platform.harmony.zlib.deflate
import platform.harmony.zlib.deflateEnd
import platform.harmony.zlib.inflate
import platform.harmony.zlib.inflateEnd
import platform.harmony.zlib.inflateReset
import platform.harmony.zlib.z_stream
import platform.harmony.zlib.zlibDeflateInit
import platform.harmony.zlib.zlibInflateInit
import kotlin.coroutines.CoroutineContext

@OptIn(InternalAPI::class)
internal class ZlibEncoder(private val gzip: Boolean) : Encoder {
    override fun encode(source: ByteReadChannel, coroutineContext: CoroutineContext): ByteReadChannel =
        transform(source, coroutineContext, compress = true)

    override fun decode(source: ByteReadChannel, coroutineContext: CoroutineContext): ByteReadChannel =
        transform(source, coroutineContext, compress = false)

    override fun encode(source: ByteWriteChannel, coroutineContext: CoroutineContext): ByteWriteChannel =
        CoroutineScope(coroutineContext).reader(autoFlush = true) {
            try {
                transform(channel, source, compress = true)
                source.flush()
            }
            catch (cause: Throwable) {
                source.cancel(cause)
                throw cause
            }
        }.channel

    private fun transform(source: ByteReadChannel, context: CoroutineContext, compress: Boolean): ByteReadChannel {
        val worker = CoroutineScope(context).writer(autoFlush = true) { transform(source, channel, compress) }
        source.attachWriterJob(worker)
        return worker.channel
    }

    private suspend fun transform(source: ByteReadChannel, destination: ByteWriteChannel, compress: Boolean) = memScoped {
        val windowBits = when {
            gzip -> GZIP_WINDOW_BITS
            compress -> ZLIB_WINDOW_BITS
            else -> deflateWindowBits(source)
        }
        val stream = alloc<z_stream>()
        val status = if (compress) zlibDeflateInit(stream.ptr, windowBits) else zlibInflateInit(stream.ptr, windowBits)
        if (status != Z_OK) throw IOException("Could not initialize HTTP compression ($status)")

        try {
            val input = ByteArray(BUFFER_SIZE)
            val output = ByteArray(BUFFER_SIZE)
            var size = 0
            var offset = 0
            var sourceEnded = false
            var streamEnded = false
            var drainOutput = false

            while (true) {
                currentCoroutineContext().ensureActive()
                if (offset == size && !sourceEnded && !drainOutput) {
                    val count = source.readAvailable(input)
                    if (count == 0) continue
                    sourceEnded = count < 0
                    if (sourceEnded) source.closedCause?.let { throw it }
                    size = count.coerceAtLeast(0)
                    offset = 0
                }
                if (streamEnded) {
                    if (sourceEnded) break
                    if (!gzip) throw IOException("Unexpected data after the deflate stream")
                    val reset = inflateReset(stream.ptr)
                    if (reset != Z_OK) throw IOException("Could not reset the gzip decoder ($reset)")
                    streamEnded = false
                }

                val remaining = size - offset
                val result = input.usePinned { inputPin ->
                    output.usePinned { outputPin ->
                        stream.next_in = inputPin.addressOf(if (remaining == 0) 0 else offset).reinterpret()
                        stream.avail_in = remaining.toUInt()
                        stream.next_out = outputPin.addressOf(0).reinterpret()
                        stream.avail_out = output.size.toUInt()
                        if (compress) deflate(stream.ptr, if (sourceEnded) Z_FINISH else Z_SYNC_FLUSH)
                        else inflate(stream.ptr, Z_NO_FLUSH)
                    }
                }

                val consumed = remaining - stream.avail_in.toInt()
                val produced = output.size - stream.avail_out.toInt()
                offset += consumed
                streamEnded = result == Z_STREAM_END
                drainOutput = !streamEnded && produced == output.size
                if (result != Z_OK && result != Z_BUF_ERROR && !streamEnded) {
                    val message = stream.msg?.toKString() ?: result.toString()
                    throw IOException("Invalid HTTP compression stream ($message)")
                }
                if (consumed == 0 && produced == 0 && !streamEnded) {
                    if (sourceEnded) throw EOFException("Incomplete HTTP compression stream")
                    if (remaining > 0) throw IOException("HTTP compression made no progress")
                }
                if (produced > 0) destination.writeFully(output, 0, produced)
                if (compress && streamEnded) break
            }
        }
        finally {
            if (compress) deflateEnd(stream.ptr)
            else inflateEnd(stream.ptr)
        }
    }

    private suspend fun deflateWindowBits(source: ByteReadChannel): Int {
        val header = source.peek(2) ?: throw source.closedCause ?: EOFException("Missing deflate header")
        val method = header[0].toInt() and 0xff
        val flags = header[1].toInt() and 0xff
        val wrapped = method and 0x0f == 8 && method shr 4 <= 7 && (method * 256 + flags) % 31 == 0
        return if (wrapped) ZLIB_WINDOW_BITS else -ZLIB_WINDOW_BITS
    }

    private companion object {
        const val BUFFER_SIZE = 8192
        const val ZLIB_WINDOW_BITS = 15
        const val GZIP_WINDOW_BITS = ZLIB_WINDOW_BITS + 16
    }
}
