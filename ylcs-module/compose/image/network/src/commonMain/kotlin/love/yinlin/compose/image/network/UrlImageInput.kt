package love.yinlin.compose.image.network

import androidx.compose.runtime.Stable
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageFetchContext

@Stable
class UrlImageInput(val url: String, headers: Map<String, String> = emptyMap()) : ImageInput {
    val headers: Map<String, String> = headers.toMap()

    private val key = lazy {
        if (this.headers.isEmpty()) "web:${url.length}:$url"
        else buildString {
            append("web:").append(url.length).append(':').append(url)

            for ([key, value] in this@UrlImageInput.headers.entries.sortedBy { it.key.lowercase() }) {
                val lowerKey = key.lowercase()
                append(lowerKey.length).append(':').append(lowerKey)
                append(value.length).append(':').append(value)
            }
        }
    }

    override val cacheKey: String by key

    override val preparedCacheKey: String? get() = if (key.isInitialized()) key.value else null

    override suspend fun fetch(context: ImageFetchContext) = context.fetchHttp(url, headers)

    override fun equals(other: Any?): Boolean = other is UrlImageInput && url == other.url && headers == other.headers
    override fun hashCode(): Int = 31 * url.hashCode() + headers.hashCode()
}
