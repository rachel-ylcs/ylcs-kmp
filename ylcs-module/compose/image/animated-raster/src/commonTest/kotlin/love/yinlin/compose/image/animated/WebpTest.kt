package love.yinlin.compose.image.animated

import kotlinx.coroutines.test.runTest
import love.yinlin.compose.image.core.ByteArrayImageResult
import love.yinlin.compose.image.core.ImageOptions
import love.yinlin.compose.image.core.ImageFetchContext
import love.yinlin.compose.image.core.ImageFormat
import love.yinlin.compose.image.core.ImageInput
import love.yinlin.compose.image.core.ImageProbe
import love.yinlin.compose.image.core.ImageSource
import love.yinlin.compose.image.standard.Webp
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class WebpTest {
    @Test
    fun detectsTheAnimatedFormatEvenWhenAnimationIsDisabled() = runTest {
        val input = probe(header(animated = true), ImageOptions.DisableAnimate)
        val formats: List<ImageFormat> = [AnimatedWebp, Webp]
        assertSame(AnimatedWebp, Webp.detect(input, formats))
        assertSame(AnimatedWebp, AnimatedWebp.detect(input, formats))
        assertSame(Webp, Webp.detect(input, [Webp]))
    }

    @Test
    fun choosesTheFirstRegisteredAnimatedWebpImplementation() = runTest {
        val custom = object : ImageFormat by AnimatedWebp {}
        val input = probe(header(animated = true), ImageOptions.Default)
        assertSame(custom, Webp.detect(input, [custom, AnimatedWebp, Webp]))
    }

    @Test
    fun redirectsStaticWebpOnlyToARegisteredFormat() = runTest {
        val input = probe(header(animated = false), ImageOptions.Default)
        assertSame(Webp, Webp.detect(input, [Webp]))
        assertSame(Webp, AnimatedWebp.detect(input, [AnimatedWebp, Webp]))
        assertNull(AnimatedWebp.detect(input, [AnimatedWebp]))
    }

    private fun header(animated: Boolean): ByteArray = ByteArray(30).apply {
        "RIFF".encodeToByteArray().copyInto(this)
        "WEBPVP8X".encodeToByteArray().copyInto(this, 8)
        this[16] = 10
        this[20] = if (animated) 2 else 0
    }

    private fun probe(bytes: ByteArray, config: ImageOptions): ImageProbe = object : ImageProbe {
        override val source = ImageSource(object : ImageInput {
            override val cacheKey = "test"
            override suspend fun fetch(context: ImageFetchContext) = ByteArrayImageResult(bytes)
        }, config)

        override suspend fun input(index: Int, cacheEncoded: Boolean) = ByteArrayImageResult(bytes)
    }
}
