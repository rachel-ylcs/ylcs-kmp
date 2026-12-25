package love.yinlin.compose.image.core

interface ImageFetchContext {
    val maxBytes: Int
    fun progress(received: Long, total: Long?)
    suspend fun fetchHttp(url: String, headers: Map<String, String>): ByteArrayImageResult
}
