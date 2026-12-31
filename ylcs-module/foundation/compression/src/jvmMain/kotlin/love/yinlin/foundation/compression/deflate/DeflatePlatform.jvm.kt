package love.yinlin.foundation.compression.deflate

internal actual object DeflatePlatform {
    actual val enabled: Boolean = true
    actual fun encoder(): RawDeflateEngine? = JvmDeflateEncoder()
    actual fun decoder(inputSize: Int?): RawDeflateEngine? = if (inputSize != null && inputSize <= 1024) null else JvmDeflateDecoder()
}
