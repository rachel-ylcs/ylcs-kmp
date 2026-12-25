package love.yinlin.compose.image.standard

import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageContentKey

class BytesImageInput(bytes: ByteArray) : ImageInput {
    private val data = bytes.copyOf()
    override val cacheKey: String by lazy { "bytes:${ImageContentKey.hash(data)}" }

    override suspend fun fetch(context: ImageFetchContext): ByteArrayImageResult {
        require(data.size in 1 .. context.maxBytes) { "Image input exceeds the byte budget" }
        return ByteArrayImageResult(data)
    }
}
