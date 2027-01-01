package love.yinlin.compose.image.network

import androidx.compose.runtime.Stable
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@Suppress("HttpUrlsUsage")
@Stable
class HttpImageReader(private val client: HttpClient) {
    suspend fun read(url: String, requestHeaders: Map<String, String>, maxBytes: Int, onProgress: (Long, Long?) -> Unit): ByteArray {
        require(url.startsWith("https://", true) || url.startsWith("http://", true)) { "Expected an HTTP image URL" }
        require(maxBytes > 0) { "Image response exceeds the byte budget" }

        return client.prepareGet(url) {
            for ([key, value] in requestHeaders) {
                headers.append(key, value)
            }
        }.execute { response ->
            check(response.status.value in 200 .. 299) { "Image HTTP ${response.status.value}" }

            val total = response.contentLength()?.takeIf { it >= 0L }
            require(total == null || total <= maxBytes) { "Image response exceeds the byte budget" }

            val channel = response.bodyAsChannel()

            currentCoroutineContext().ensureActive()

            val bytes = total?.takeIf { it > 0L }?.let { ByteArray(it.toInt()) }
            var offset = 0
            var extra: Buffer? = null
            var chunk: ByteArray? = null

            onProgress(0, total)
            var lastProgress = TimeSource.Monotonic.markNow()

            while (true) {
                currentCoroutineContext().ensureActive()

                val direct = bytes != null && offset < bytes.size
                val count = if (direct) channel.readAvailable(bytes, offset, bytes.size - offset)
                else {
                    if (chunk == null && !channel.awaitContent(1)) break
                    val scratch = chunk ?: ByteArray(8192).also { chunk = it }
                    channel.readAvailable(scratch)
                }

                if (count < 0) break
                if (count == 0) continue

                if (direct) offset += count
                else {
                    require(offset.toLong() + (extra?.size ?: 0L) + count <= maxBytes) { "Image response exceeds the byte budget" }

                    val buffer = extra ?: Buffer().also { extra = it }
                    buffer.write(requireNotNull(chunk), 0, count)
                }

                if (lastProgress.elapsedNow() >= 100.milliseconds) {
                    onProgress(offset.toLong() + (extra?.size ?: 0L), total)
                    lastProgress = TimeSource.Monotonic.markNow()
                }
            }

            channel.closedCause?.let { throw it }
            val tail = extra
            val received = offset.toLong() + (tail?.size ?: 0L)
            require(received > 0L) { "Empty image response" }

            onProgress(received, total)

            when {
                bytes == null -> requireNotNull(tail).readByteArray()
                tail == null -> if (offset == bytes.size) bytes else bytes.copyOf(offset)
                else -> {
                    val result = bytes.copyOf(received.toInt())

                    while (!tail.exhausted()) {
                        offset += tail.readAtMostTo(result, offset, result.size)
                    }
                    result
                }
            }
        }
    }
}
