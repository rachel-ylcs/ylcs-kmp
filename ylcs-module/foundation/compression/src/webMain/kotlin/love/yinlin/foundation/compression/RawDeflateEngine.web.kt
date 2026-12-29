package love.yinlin.foundation.compression

internal actual fun platformDeflateEncoder(): RawDeflateEngine? = null

internal actual fun platformDeflateDecoder(inputSize: Int?): RawDeflateEngine? = null

internal actual val hasPlatformDeflate: Boolean = false
