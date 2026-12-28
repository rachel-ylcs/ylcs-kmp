package love.yinlin.compose.image.loader

import love.yinlin.compose.image.core.ImageCache
import love.yinlin.compose.image.core.ImageData
import love.yinlin.compose.image.core.ImageRender
import love.yinlin.compose.image.core.ImageSize
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.standard.BytesImageInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ImageMemoryCacheTest {
    @Test
    fun retainsRecencyAcrossRepeatedHitsAndEviction() {
        val cache = ImageMemoryCache(maxBytes = 2, maxDecodePixels = 4)
        val request = ImageRequest(ImageSource(BytesImageInput(byteArrayOf(1))))
        val first = result(1)
        cache.put("a", "a", first)
        cache.put("b", "b", result(1))
        assertSame(first, cache.get("a", "a", request))
        assertSame(first, cache.get("a", "a", request))

        cache.put("c", "c", result(1))
        assertNull(cache.get("b", "b", request))
        assertSame(first, cache.get("a", "a", request))
        cache.put("a", "a", result(3))
        assertNull(cache.get("a", "a", request))
        assertEquals(1L, cache.size)
        cache.clear()
        assertNull(cache.get("c", "c", request))
    }

    private fun result(bytes: Long): ImageResult = ImageResult(object : ImageData {
        override val size = ImageSize(1, 1)
        override val originalSize = size
        override val byteCount = bytes
    }, ImageCache.Exact, ImageRender.Raster)
}
