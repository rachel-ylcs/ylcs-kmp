package love.yinlin.compose.image.core

interface ImageInput {
    val cacheKey: String
    suspend fun fetch(context: ImageFetchContext): ImageInputResult
}
