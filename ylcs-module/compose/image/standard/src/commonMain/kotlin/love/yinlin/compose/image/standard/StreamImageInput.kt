package love.yinlin.compose.image.standard

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import kotlinx.io.Source
import kotlinx.io.readByteArray
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput

class StreamImageInput(key: String, private val open: suspend () -> Source) : ImageInput {
    override val cacheKey = "stream:$key"

    override suspend fun fetch(context: ImageFetchContext): ByteArrayImageResult = open().use { source ->
        val buffer = Buffer()
        val chunk = ByteArray(8192)
        while (!source.exhausted()) {
            currentCoroutineContext().ensureActive()
            val count = source.readAtMostTo(chunk)
            if (count < 0) break
            require(buffer.size + count <= context.maxBytes) { "Image stream exceeds the byte budget" }
            buffer.write(chunk, 0, count)
            context.progress(buffer.size, null)
        }
        require(buffer.size > 0) { "Empty image stream" }
        ByteArrayImageResult(buffer.readByteArray())
    }
}
