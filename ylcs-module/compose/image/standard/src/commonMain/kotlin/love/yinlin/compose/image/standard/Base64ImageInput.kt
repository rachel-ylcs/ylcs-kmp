package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageContentKey
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput
import kotlin.io.encoding.Base64

@Stable
data class Base64ImageInput(val text: String) : ImageInput {
    private val key = lazy { "base64:${ImageContentKey.hash(text)}" }
    override val cacheKey: String by key
    override val preparedCacheKey: String? get() = if (key.isInitialized()) key.value else null

    override suspend fun fetch(context: ImageFetchContext): ByteArrayImageResult {
        require(text.length.toLong() <= (context.maxBytes.toLong() + 2L) / 3L * 4L) { "Base64 image exceeds the byte budget" }

        val result = Base64.decode(text)
        require(result.size in 1 .. context.maxBytes) { "Base64 image is empty or exceeds the byte budget" }

        return ByteArrayImageResult(result)
    }
}
