package love.yinlin.foundation.compression

import love.yinlin.foundation.compression.brotli.Brotli
import love.yinlin.foundation.compression.snappy.Snappy
import love.yinlin.foundation.compression.zstandard.Zstandard

internal enum class PlatformCompressionFormat(val minEncodeSize: Int, val sampleBeforeEncoding: Boolean = false) {
    Lz4(256),
    Snappy(256),
    Zstandard(2048, sampleBeforeEncoding = true),
    Brotli(2048, sampleBeforeEncoding = true),
    Xz(2048, sampleBeforeEncoding = true),
}
