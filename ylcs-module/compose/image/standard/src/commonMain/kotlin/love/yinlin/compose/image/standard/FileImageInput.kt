package love.yinlin.compose.image.standard

import androidx.compose.runtime.Stable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import love.yinlin.coroutines.Coroutines
import love.yinlin.foundation.fs.File
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageInputResult

@Stable
data class FileImageInput(val file: File) : ImageInput {
    override val cacheKey: String get() = "file:${file.path}"
    override val preparedCacheKey: String get() = cacheKey

    override suspend fun fetch(context: ImageFetchContext): ImageInputResult = Coroutines.io {
        val size = file.fileSize()
        val maxBytes = context.maxBytes
        require(size in 1L .. maxBytes.toLong()) { "Image file is empty or exceeds the byte budget" }

        val bytes = file.read { input ->
            val bytes = ByteArray(size.toInt())
            var offset = 0

            while (offset < bytes.size) {
                currentCoroutineContext().ensureActive()
                val count = input.readAtMostTo(bytes, offset, bytes.size)
                if (count < 0) break
                offset += count
            }

            if (offset < bytes.size) bytes.copyOf(offset)
            else if (input.exhausted()) bytes
            else {
                val extra = Buffer()

                while (!input.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    if (input.readAtMostTo(extra, 8192L) < 0L) break
                    require(bytes.size + extra.size <= maxBytes) { "Image file exceeds the byte budget" }
                }

                val result = bytes.copyOf(bytes.size + extra.size.toInt())
                var position = bytes.size

                while (!extra.exhausted()) {
                    position += extra.readAtMostTo(result, position, result.size)
                }

                result
            }
        }

        require(bytes.isNotEmpty()) { "Empty image file" }
        ByteArrayImageResult(bytes)
    }
}
