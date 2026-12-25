package love.yinlin.compose.image.core

interface ImageProbe {
    val source: ImageSource
    suspend fun input(index: Int, cacheEncoded: Boolean = true): ImageInputResult
}
