package love.yinlin.compose.image.core

import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ImageSizeTest {
    @Test
    fun preservesFullWidthAndHeightWhenPacked() {
        val size = ImageSize(Int.MAX_VALUE, Int.MAX_VALUE - 1)

        assertEquals(Int.MAX_VALUE, size.width)
        assertEquals(Int.MAX_VALUE - 1, size.height)
        assertEquals(Int.MAX_VALUE.toLong() * (Int.MAX_VALUE - 1), size.pixels)
        assertEquals(size, ImageSize(IntSize(Int.MAX_VALUE, Int.MAX_VALUE - 1)))
        assertEquals(ImageSize(1, Int.MAX_VALUE - 1), size.copy(width = 1))
        assertFailsWith<IllegalArgumentException> { ImageSize(-1, 1) }
        assertFailsWith<IllegalArgumentException> { ImageSize(1, -1) }
    }

    @Test
    fun samplesToFitOrFillWithoutUpscaling() {
        val source = ImageSize(800, 400)
        val target = ImageSize(300, 300)
        assertEquals(ImageSize(300, 150), source.sampled(target, scaleToFill = false, maxDecodePixels = 1_000_000))
        assertEquals(ImageSize(600, 300), source.sampled(target, scaleToFill = true, maxDecodePixels = 1_000_000))
        assertEquals(source, source.sampled(ImageSize(1000, 1000), scaleToFill = true, maxDecodePixels = Long.MAX_VALUE))
    }

    @Test
    fun enforcesSourceAndOutputLimits() {
        assertEquals(ImageSize(100, 50), ImageSize(800, 400).sampled(null, scaleToFill = false, maxDecodePixels = 5_000))
        assertEquals(ImageSize(16384, 1), ImageSize(32768, 1).sampled(null, scaleToFill = false, maxDecodePixels = 50_000))
        assertFailsWith<IllegalArgumentException> {
            ImageSize(16384, 16384).sampled(ImageSize(100, 100), scaleToFill = false, maxDecodePixels = 50_000)
        }
    }
}
