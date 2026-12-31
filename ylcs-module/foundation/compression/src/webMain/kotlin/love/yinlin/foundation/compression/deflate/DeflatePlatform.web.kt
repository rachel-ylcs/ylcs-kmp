package love.yinlin.foundation.compression.deflate

internal actual object DeflatePlatform {
    actual val enabled: Boolean = false
    actual fun encoder(): RawDeflateEngine? = null
    actual fun decoder(inputSize: Int?): RawDeflateEngine? = null
}
