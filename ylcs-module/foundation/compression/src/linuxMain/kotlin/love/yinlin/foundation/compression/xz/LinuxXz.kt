@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression.xz

import kotlin.native.concurrent.ThreadLocal
import kotlinx.cinterop.*
import love.yinlin.exception.cleaning
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.PlatformCompression
import love.yinlin.foundation.compression.loadLinuxCompression
import love.yinlin.foundation.compression.symbol

@ThreadLocal
private var xzEncodeBuffer: ByteArray? = null

internal class LinuxXz private constructor(
    private val compress: CPointer<CFunction<(UInt, UInt, COpaquePointer?, CPointer<ByteVar>, ULong, CPointer<ByteVar>, CPointer<ULongVar>, ULong) -> Int>>,
    private val decompress: CPointer<CFunction<(CPointer<ULongVar>, UInt, COpaquePointer?, CPointer<ByteVar>, CPointer<ULongVar>, ULong, CPointer<ByteVar>, CPointer<ULongVar>, ULong) -> Int>>,
    private val filterEncoder: FilterEncoder?,
) : PlatformCompression {
    companion {
        private const val MAX_CACHED_ENCODE_BUFFER = 64 * 1024 + 256
        private const val DECODER_MEMORY_LIMIT = 64uL * 1024uL * 1024uL
        private const val CHECK_CRC32 = 1u

        val system by lazy {
            loadLinuxCompression("liblzma.so.5") { library ->
                LinuxXz(
                    library.symbol("lzma_easy_buffer_encode") ?: return@loadLinuxCompression null,
                    library.symbol("lzma_stream_buffer_decode") ?: return@loadLinuxCompression null,
                    FilterEncoder.load(library),
                )
            }
        }

        private inline fun encodeBuffer(
            source: ByteArray,
            target: ByteArray,
            compress: (CPointer<ByteVar>, CPointer<ByteVar>, CPointer<ULongVar>) -> Int,
        ): Int? = memScoped {
            val written = alloc<ULongVar>()
            written.value = 0uL
            source.usePinned { input ->
                target.usePinned { output ->
                    val status = compress(input.addressOf(0), output.addressOf(0), written.ptr)
                    if (status == 0 && written.value in 1uL .. target.size.toULong()) written.value.toInt() else null
                }
            }
        }
    }

    private class FilterEncoder(
        private val parseFilters: CPointer<CFunction<(CPointer<ByteVar>, CPointer<IntVar>?, COpaquePointer, UInt, COpaquePointer?) -> CPointer<ByteVar>?>>,
        private val freeFilters: CPointer<CFunction<(COpaquePointer, COpaquePointer?) -> Unit>>,
        private val compress: CPointer<CFunction<(COpaquePointer, UInt, COpaquePointer?, CPointer<ByteVar>, ULong, CPointer<ByteVar>, CPointer<ULongVar>, ULong) -> Int>>,
    ) {
        companion {
            fun load(library: COpaquePointer): FilterEncoder? {
                return FilterEncoder(
                    library.symbol("lzma_str_to_filters") ?: return null,
                    library.symbol("lzma_filters_free") ?: return null,
                    library.symbol("lzma_stream_buffer_encode") ?: return null,
                )
            }
        }

        fun encode(configuration: String, source: ByteArray, target: ByteArray): Int? = memScoped {
            // Five lzma_filter records (including the terminator). Each record
            // contains a uint64_t id and an options pointer on Linux x64.
            val filters = allocArray<ULongVar>(10)
            if (parseFilters(configuration.cstr.getPointer(this), null, filters, 0u, null) != null) return@memScoped null

            cleaning({
                encodeBuffer(source, target) { input, output, written ->
                    compress(filters, CHECK_CRC32, null, input, source.size.toULong(), output, written, target.size.toULong())
                }
            }) {
                freeFilters(filters, null)
            }
        }
    }

    override fun encode(source: ByteArray, target: ByteArray): Int? {
        val configuration = when {
            source.size <= 4096 -> "lzma2:preset=0,dict=4KiB"
            source.size <= 16384 -> "lzma2:preset=0,dict=16KiB"
            source.size <= 65536 -> "lzma2:preset=0,dict=64KiB"
            else -> null
        }

        if (configuration != null) {
            val size = filterEncoder?.encode(configuration, source, target)
            if (size != null) return size
        }

        return encodeBuffer(source, target) { input, output, written ->
            compress(0u, CHECK_CRC32, null, input, source.size.toULong(), output, written, target.size.toULong())
        }
    }

    override fun encodeTo(source: ByteArray, bound: Int, output: CompressionOutput): Boolean {
        if (bound > MAX_CACHED_ENCODE_BUFFER) return super.encodeTo(source, bound, output)
        val scratch = xzEncodeBuffer?.takeIf { it.size == bound } ?: ByteArray(bound)
        xzEncodeBuffer = null

        return cleaning({
            val count = encode(source, scratch) ?: return false
            output.write(scratch, 0, count)
            true
        }) {
            scratch.fill(0)
            xzEncodeBuffer = scratch
        }
    }

    override fun decode(source: ByteArray, start: Int, end: Int, target: ByteArray, offset: Int, size: Int): Int? = memScoped {
        val memoryLimit = alloc<ULongVar>()
        val consumed = alloc<ULongVar>()
        val written = alloc<ULongVar>()
        memoryLimit.value = DECODER_MEMORY_LIMIT
        consumed.value = 0uL
        written.value = 0uL
        val available = (end - start).toULong()
        source.usePinned { input ->
            target.usePinned { output ->
                val status = decompress(memoryLimit.ptr, 0u, null, input.addressOf(start), consumed.ptr, available, output.addressOf(offset), written.ptr, size.toULong())
                if (status == 0 && consumed.value == available && written.value == size.toULong()) end - start else null
            }
        }
    }
}
