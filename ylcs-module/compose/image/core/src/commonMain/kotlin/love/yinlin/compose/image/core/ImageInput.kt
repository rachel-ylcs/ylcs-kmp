package love.yinlin.compose.image.core

interface ImageInput {
    val cacheKey: String
    /** The same value as [cacheKey] when it is available without expensive work on the caller's context. */
    val preparedCacheKey: String? get() = null
    /** Whether fetching uses already resident data without waiting for external I/O. */
    val isInMemory: Boolean get() = false
    suspend fun fetch(context: ImageFetchContext): ImageInputResult
}
