package love.yinlin.foundation.compression

internal expect object DeflatePlatform {
    val enabled: Boolean
    fun encoder(): RawDeflateEngine?
    fun decoder(inputSize: Int?): RawDeflateEngine?
}
