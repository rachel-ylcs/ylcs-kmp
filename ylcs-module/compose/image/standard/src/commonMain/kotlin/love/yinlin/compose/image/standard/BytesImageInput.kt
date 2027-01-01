package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageContentKey

@Stable
class BytesImageInput(bytes: ByteArray) : ImageInput {
    private val data = bytes.copyOf()
    private val key = lazy { "bytes:${ImageContentKey.hash(data)}" }
    override val cacheKey: String by key
    override val preparedCacheKey: String? get() = if (key.isInitialized()) key.value else null
    override val isInMemory: Boolean get() = true

    override suspend fun fetch(context: ImageFetchContext): ByteArrayImageResult {
        require(data.size in 1 .. context.maxBytes) { "Image input exceeds the byte budget" }
        return ByteArrayImageResult(data)
    }
}
