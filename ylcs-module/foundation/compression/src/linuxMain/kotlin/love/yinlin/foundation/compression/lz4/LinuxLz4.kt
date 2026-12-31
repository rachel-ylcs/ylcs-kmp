@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression.lz4

import kotlinx.cinterop.*
import love.yinlin.foundation.compression.PlatformCompression
import love.yinlin.foundation.compression.loadLinuxCompression
import love.yinlin.foundation.compression.symbol

internal class LinuxLz4 private constructor(
    private val compress: CPointer<CFunction<(CPointer<ByteVar>, CPointer<ByteVar>, Int, Int) -> Int>>,
    private val decompress: CPointer<CFunction<(CPointer<ByteVar>, CPointer<ByteVar>, Int, Int) -> Int>>,
) : PlatformCompression {
    companion {
        val system by lazy {
            loadLinuxCompression("liblz4.so.1") { library ->
                LinuxLz4(
                    library.symbol("LZ4_compress_default") ?: return@loadLinuxCompression null,
                    library.symbol("LZ4_decompress_safe") ?: return@loadLinuxCompression null,
                )
            }
        }
    }

    override fun encode(source: ByteArray, target: ByteArray): Int? = source.usePinned { input ->
        target.usePinned { output ->
            val count = compress(input.addressOf(0), output.addressOf(0), source.size, target.size)
            count.takeIf { it in 1 .. target.size }
        }
    }

    override fun decode(source: ByteArray, start: Int, end: Int, target: ByteArray, offset: Int, size: Int): Int? = source.usePinned { input ->
        target.usePinned { output ->
            val count = decompress(input.addressOf(start), output.addressOf(offset), end - start, size)
            if (count == size) end - start else null
        }
    }
}
