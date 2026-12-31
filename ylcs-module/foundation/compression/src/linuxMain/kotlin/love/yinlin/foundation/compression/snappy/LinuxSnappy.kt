@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.foundation.compression.snappy

import kotlinx.cinterop.*
import love.yinlin.foundation.compression.PlatformCompression
import love.yinlin.foundation.compression.loadLinuxCompression
import love.yinlin.foundation.compression.symbol

internal class LinuxSnappy private constructor(
    private val compress: CPointer<CFunction<(CPointer<ByteVar>, ULong, CPointer<ByteVar>, CPointer<ULongVar>) -> Int>>,
    private val decompress: CPointer<CFunction<(CPointer<ByteVar>, ULong, CPointer<ByteVar>, CPointer<ULongVar>) -> Int>>,
) : PlatformCompression {
    companion {
        val system by lazy {
            loadLinuxCompression("libsnappy.so.1") { library ->
                LinuxSnappy(
                    library.symbol("snappy_compress") ?: return@loadLinuxCompression null,
                    library.symbol("snappy_uncompress") ?: return@loadLinuxCompression null,
                )
            }
        }
    }

    override fun encode(source: ByteArray, target: ByteArray): Int? = memScoped {
        val length = alloc<ULongVar>()
        length.value = target.size.toULong()
        source.usePinned { input ->
            target.usePinned { output ->
                val status = compress(input.addressOf(0), source.size.toULong(), output.addressOf(0), length.ptr)
                if (status == 0 && length.value in 1uL .. target.size.toULong()) length.value.toInt() else null
            }
        }
    }

    override fun decode(source: ByteArray, start: Int, end: Int, target: ByteArray, offset: Int, size: Int): Int? = memScoped {
        val length = alloc<ULongVar>()
        length.value = size.toULong()
        source.usePinned { input ->
            target.usePinned { output ->
                val status = decompress(input.addressOf(start), (end - start).toULong(), output.addressOf(offset), length.ptr)
                if (status == 0 && length.value == size.toULong()) end - start else null
            }
        }
    }
}
