package love.yinlin.compose.image.core

interface ImageProbe {
    val source: ImageSource
    suspend fun input(index: Int, cacheEncoded: Boolean = true): ImageInputResult
    /** A read-only input prefix that may be shared by detectors within the request. */
    suspend fun readPrefix(index: Int, maxBytes: Int): ByteArray? = input(index).readPrefix(maxBytes)
}
