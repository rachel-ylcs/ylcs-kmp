package love.yinlin.compose.image.standard

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import love.yinlin.coroutines.Coroutines
import love.yinlin.foundation.fs.File
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageInputResult

data class FileImageInput(val file: File) : ImageInput {
    override val cacheKey: String get() = "file:${file.path}"

    override suspend fun fetch(context: ImageFetchContext): ImageInputResult = Coroutines.io {
        val size = file.fileSize()
        require(size in 1L .. context.maxBytes.toLong()) { "Image file is empty or exceeds the byte budget" }
        FileImageResult(file, size, context.maxBytes)
    }
}

private class FileImageResult(private val file: File, override val byteCount: Long, private val maxBytes: Int) : ImageInputResult {
    private var bytes: ByteArray? = null

    override suspend fun readByteArray(): ByteArray = bytes ?: load().also { bytes = it }

    private suspend fun load(): ByteArray = Coroutines.io {
        val size = byteCount

        val bytes = file.read { input ->
            val bytes = ByteArray(size.toInt())
            var offset = 0

            while (offset < bytes.size) {
                currentCoroutineContext().ensureActive()
                val count = input.readAtMostTo(bytes, offset, offset + minOf(bytes.size - offset, 8192))
                if (count < 0) break
                offset += count
            }

            if (offset < bytes.size) bytes.copyOf(offset)
            else if (input.exhausted()) bytes
            else {
                val extra = Buffer()
                val chunk = ByteArray(8192)

                while (!input.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val count = input.readAtMostTo(chunk)
                    require(bytes.size + extra.size + count <= maxBytes) { "Image file exceeds the byte budget" }
                    extra.write(chunk, 0, count)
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
        bytes
    }
}
