package love.yinlin.foundation.compression


internal actual fun platformCompression(format: PlatformCompressionFormat): PlatformCompression? = when (format) {
    PlatformCompressionFormat.Lz4 -> AppleCompression.lz4
    PlatformCompressionFormat.Brotli -> AppleCompression.brotli
    else -> null
}
