package love.yinlin.compose.image.network

import kotlin.test.Test
import kotlin.test.assertEquals

class UrlImageInputTest {
    @Test
    fun preservesTheLegacyDiskCacheKeyWithoutHeaders() {
        val source = UrlImageInput("https://example.test/a.png")
        assertEquals("web:26:https://example.test/a.png", source.cacheKey)
    }

    @Test
    fun preservesTheLegacyDiskCacheKeyForHeaderVariants() {
        val headers = linkedMapOf("X-Version" to "2", "Accept" to "image/png")
        val url = "https://example.test/a.png"
        val source = UrlImageInput(url, headers)
        headers["Accept"] = "image/webp"

        assertEquals("web:26:https://example.test/a.png6:accept9:image/png9:x-version1:2", source.cacheKey)
    }
}
