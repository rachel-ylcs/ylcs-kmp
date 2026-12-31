@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression.zstandard

import kotlinx.cinterop.*
import love.yinlin.foundation.compression.PlatformCompression
import love.yinlin.foundation.compression.loadLinuxCompression
import love.yinlin.foundation.compression.symbol

internal class LinuxZstandard private constructor(
    private val compress: CPointer<CFunction<(CPointer<ByteVar>, ULong, CPointer<ByteVar>, ULong, Int) -> ULong>>,
    private val decompress: CPointer<CFunction<(CPointer<ByteVar>, ULong, CPointer<ByteVar>, ULong) -> ULong>>,
    private val findFrameSize: CPointer<CFunction<(CPointer<ByteVar>, ULong) -> ULong>>,
) : PlatformCompression {
    companion {
        val system by lazy {
            loadLinuxCompression("libzstd.so.1") { library ->
                LinuxZstandard(
                    library.symbol("ZSTD_compress") ?: return@loadLinuxCompression null,
                    library.symbol("ZSTD_decompress") ?: return@loadLinuxCompression null,
                    library.symbol("ZSTD_findFrameCompressedSize") ?: return@loadLinuxCompression null,
                )
            }
        }
    }

    override fun encode(source: ByteArray, target: ByteArray): Int? = source.usePinned { input ->
        target.usePinned { output ->
            val count = compress(output.addressOf(0), target.size.toULong(), input.addressOf(0), source.size.toULong(), 1)
            if (count in 1uL .. target.size.toULong()) count.toInt() else null
        }
    }

    override fun decode(source: ByteArray, start: Int, end: Int, target: ByteArray, offset: Int, size: Int): Int? = source.usePinned { input ->
        val address = input.addressOf(start)
        val available = (end - start).toULong()
        val frameSize = findFrameSize(address, available)

        if (frameSize !in 1uL .. available) return null

        target.usePinned { output ->
            val count = decompress(output.addressOf(offset), size.toULong(), address, frameSize)
            if (count == size.toULong()) frameSize.toInt() else null
        }
    }
}
