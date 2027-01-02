package love.yinlin.foundation.compression

internal enum class PlatformCompressionFormat(val minEncodeSize: Int, val sampleBeforeEncoding: Boolean = false) {
    Lz4(256),
    Snappy(256),
    Zstandard(2048, sampleBeforeEncoding = true),
    Brotli(2048, sampleBeforeEncoding = true),
    Xz(2048, sampleBeforeEncoding = true),
}
