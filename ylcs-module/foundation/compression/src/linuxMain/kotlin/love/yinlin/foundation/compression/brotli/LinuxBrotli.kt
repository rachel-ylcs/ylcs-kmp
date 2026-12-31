@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression.brotli

import kotlinx.cinterop.*
import love.yinlin.foundation.compression.PlatformCompression
import love.yinlin.foundation.compression.loadLinuxCompression
import love.yinlin.foundation.compression.symbol

internal object LinuxBrotli : PlatformCompression {
    private const val SUCCESS = 1
    private const val NEEDS_MORE_OUTPUT = 3

    private val compress: CPointer<CFunction<(Int, Int, Int, ULong, CPointer<ByteVar>, CPointer<ULongVar>, CPointer<ByteVar>) -> Int>>? by lazy {
        loadLinuxCompression("libbrotlienc.so.1") { it.symbol("BrotliEncoderCompress") }
    }

    private val decoder by lazy {
        loadLinuxCompression("libbrotlidec.so.1") { library ->
            Decoder(
                library.symbol("BrotliDecoderCreateInstance") ?: return@loadLinuxCompression null,
                library.symbol("BrotliDecoderDestroyInstance") ?: return@loadLinuxCompression null,
                library.symbol("BrotliDecoderDecompressStream") ?: return@loadLinuxCompression null,
            )
        }
    }

    val system: PlatformCompression? by lazy { if (compress != null || decoder != null) this else null }

    override fun encode(source: ByteArray, target: ByteArray): Int? {
        val compress = compress ?: return null
        return memScoped {
            val length = alloc<ULongVar>()
            length.value = target.size.toULong()
            source.usePinned { input ->
                target.usePinned { output ->
                    val status = compress(0, 20, 0, source.size.toULong(), input.addressOf(0), length.ptr, output.addressOf(0))
                    if (status != 0 && length.value in 1uL .. target.size.toULong()) length.value.toInt() else null
                }
            }
        }
    }

    override fun decode(source: ByteArray, limit: Int): ByteArray? = decoder?.decode(source, limit)

    private class Decoder(
        val create: CPointer<CFunction<(COpaquePointer?, COpaquePointer?, COpaquePointer?) -> COpaquePointer?>>,
        val destroy: CPointer<CFunction<(COpaquePointer) -> Unit>>,
        val decompress: CPointer<CFunction<(COpaquePointer, CPointer<ULongVar>, CPointer<CPointerVar<ByteVar>>, CPointer<ULongVar>, CPointer<CPointerVar<ByteVar>>, CPointer<ULongVar>?) -> Int>>,
    ) {
        fun decode(source: ByteArray, limit: Int): ByteArray? {
            if (source.isEmpty() || limit <= 0) return null
            val instance = create(null, null, null) ?: return null

            try {
                memScoped {
                    val availableInput = alloc<ULongVar>()
                    val availableOutput = alloc<ULongVar>()
                    val nextInput = alloc<CPointerVar<ByteVar>>()
                    val nextOutput = alloc<CPointerVar<ByteVar>>()
                    source.usePinned { input ->
                        availableInput.value = source.size.toULong()
                        nextInput.value = input.addressOf(0)
                        val initialSize = (source.size.toLong() * 4).coerceIn(256, 65536).toInt()
                        var result = ByteArray(minOf(limit, initialSize))
                        var written = 0

                        while (true) {
                            val capacity = result.size - written
                            availableOutput.value = capacity.toULong()
                            val status = result.usePinned { output ->
                                nextOutput.value = output.addressOf(written)
                                decompress(instance, availableInput.ptr, nextInput.ptr, availableOutput.ptr, nextOutput.ptr, null)
                            }
                            written += capacity - availableOutput.value.toInt()

                            when (status) {
                                SUCCESS -> {
                                    if (availableInput.value != 0uL) return null
                                    return if (written == result.size) result else result.copyOf(written)
                                }
                                NEEDS_MORE_OUTPUT -> {
                                    if (result.size == limit) return null
                                    result = result.copyOf(minOf(limit.toLong(), result.size.toLong() * 2).toInt())
                                }
                                else -> return null
                            }
                        }
                    }
                }
            }
            finally {
                destroy(instance)
            }

            return null
        }
    }
}
