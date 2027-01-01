package love.yinlin.compose.image.input

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.readResourceBytes

@Stable
data class ResourceImageInput(val path: String) : ImageInput {
    init {
        require(path.startsWith("composeResources/") && path.split('/').none { it == ".." })
    }

    override val cacheKey: String get() = "resource:$path"

    override val preparedCacheKey: String get() = cacheKey

    @OptIn(InternalResourceApi::class)
    override suspend fun fetch(context: ImageFetchContext): ByteArrayImageResult {
        val bytes = readResourceBytes(path)
        require(bytes.size in 1 .. context.maxBytes) { "Image resource exceeds the byte budget" }
        return ByteArrayImageResult(bytes)
    }
}
