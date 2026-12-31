package love.yinlin.foundation.compression.deflate

internal actual object DeflatePlatform {
    actual val enabled: Boolean = true
    actual fun encoder(): RawDeflateEngine? = NativeDeflateEngine(encode = true)
    actual fun decoder(inputSize: Int?): RawDeflateEngine? = NativeDeflateEngine(encode = false)
}
