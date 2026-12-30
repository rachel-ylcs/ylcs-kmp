@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)
package love.yinlin.foundation.compression

import kotlinx.cinterop.*
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.posix.*
import kotlin.experimental.ExperimentalNativeApi

internal class AppleCompression(
    private val algorithm: UInt,
    private val compress: CPointer<CompressionBuffer>,
    private val decompress: CPointer<CompressionBuffer>,
) : PlatformCompression {
    companion {
        private const val COMPRESSION_LZ4_RAW = 0x101u
        private const val COMPRESSION_BROTLI = 0xB02u

        private val system: Pair<CPointer<CompressionBuffer>, CPointer<CompressionBuffer>>? by lazy {
            val library = dlopen("/usr/lib/libcompression.dylib", RTLD_NOW or RTLD_LOCAL) ?: return@lazy null
            val compress = dlsym(library, "compression_encode_buffer")
            val decompress = dlsym(library, "compression_decode_buffer")
            if (compress == null || decompress == null) {
                dlclose(library)
                return@lazy null
            }
            compress.reinterpret<CompressionBuffer>() to decompress.reinterpret()
        }

        val lz4 by lazy {
            system?.let { [compress, decompress] -> AppleCompression(COMPRESSION_LZ4_RAW, compress, decompress) }
        }

        val brotli by lazy {
            val supported = NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(cValue<NSOperatingSystemVersion> {
                majorVersion = if (Platform.osFamily == OsFamily.MACOSX) 12 else 15
                minorVersion = 0
                patchVersion = 0
            })

            if (supported) {
                system?.let { [compress, decompress] -> AppleCompression(COMPRESSION_BROTLI, compress, decompress) }
            }
            else null
        }
    }

    override fun encode(source: ByteArray, target: ByteArray): Int? = source.usePinned { input ->
        target.usePinned { output ->
            val count = compress(output.addressOf(0), target.size.toULong(), input.addressOf(0), source.size.toULong(), null, algorithm)
            if (count in 1uL .. target.size.toULong()) count.toInt() else null
        }
    }

    override fun decode(source: ByteArray, start: Int, end: Int, target: ByteArray, offset: Int, size: Int): Int? = source.usePinned { input ->
        if (algorithm != COMPRESSION_LZ4_RAW) return null
        target.usePinned { output ->
            // The common block parser has already verified the full source range and output size.
            val count = decompress(output.addressOf(offset), size.toULong(), input.addressOf(start), (end - start).toULong(), null, COMPRESSION_LZ4_RAW)
            if (count == size.toULong()) end - start else null
        }
    }
}
