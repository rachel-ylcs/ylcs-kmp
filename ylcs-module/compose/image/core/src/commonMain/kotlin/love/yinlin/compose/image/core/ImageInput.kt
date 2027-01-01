package love.yinlin.compose.image.core

import androidx.compose.runtime.Stable

@Stable
interface ImageInput {
    val cacheKey: String
    val preparedCacheKey: String? get() = null
    val isInMemory: Boolean get() = false
    suspend fun fetch(context: ImageFetchContext): ImageInputResult
}
