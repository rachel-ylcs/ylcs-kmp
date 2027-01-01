package love.yinlin.compose.image.svg

import kotlinx.coroutines.test.runTest
import love.yinlin.compose.image.core.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SvgTest {
    @Test
    fun findsOnlyAnSvgRootAndSkipsTheLargerProbeForBinaryInputs() = runTest {
        assertTrue(Svg.detect(Probe("\uFEFF<?xml version='1.0'?><!-- icon --><x:svg xmlns:x='http://www.w3.org/2000/svg'/>")))
        val longPreamble = Probe("<!--" + " ".repeat(5000) + "--><svg/>")
        assertTrue(Svg.detect(longPreamble))
        assertEquals(1, longPreamble.fullReads)

        val svgWithLongBody = Probe("<svg>" + " ".repeat(5000) + "</svg>")
        assertTrue(Svg.detect(svgWithLongBody))
        assertEquals(0, svgWithLongBody.fullReads)
        assertFalse(Svg.detect(Probe("<html><svg/></html>")))
        assertFalse(Svg.detect(Probe("<svg xmlns='urn:other'/>")))
        val binary = Probe("GIF89a")
        assertFalse(Svg.detect(binary))
        assertEquals([32], binary.prefixSizes)
    }

    private class Probe(text: String) : ImageProbe {
        val prefixSizes = mutableListOf<Int>()
        var fullReads = 0
            private set
        private val result = ByteArrayImageResult(text.encodeToByteArray())

        override val source = ImageSource(object : ImageInput {
            override val cacheKey = "svg-detection-test"
            override suspend fun fetch(context: ImageFetchContext): ImageInputResult = result
        })

        override suspend fun input(index: Int, cacheEncoded: Boolean): ImageInputResult {
            fullReads++
            return result
        }

        override suspend fun readPrefix(index: Int, maxBytes: Int): ByteArray? {
            prefixSizes += maxBytes
            return result.readPrefix(maxBytes)
        }
    }
}
