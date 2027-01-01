package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import kotlinx.io.Source
import kotlinx.io.readByteArray
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput

@Stable
class StreamImageInput(key: String, private val open: suspend () -> Source) : ImageInput {
    override val cacheKey = "stream:$key"
    override val preparedCacheKey: String get() = cacheKey

    override suspend fun fetch(context: ImageFetchContext): ByteArrayImageResult = open().use { source ->
        val buffer = Buffer()

        while (true) {
            currentCoroutineContext().ensureActive()
            val remaining = context.maxBytes - buffer.size
            val count = source.readAtMostTo(buffer, minOf(8192L, remaining + 1))
            if (count < 0L) break
            require(buffer.size <= context.maxBytes) { "Image stream exceeds the byte budget" }
            context.progress(buffer.size, null)
        }

        require(buffer.size > 0) { "Empty image stream" }
        ByteArrayImageResult(buffer.readByteArray())
    }
}
