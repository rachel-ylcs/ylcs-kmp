package love.yinlin.compose.image.svg

import kotlinx.coroutines.test.runTest
import love.yinlin.compose.image.core.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SvgImageFormatTest {
    @Test
    fun findsOnlyAnSvgRootAndSkipsTheLargerProbeForBinaryInputs() = runTest {
        assertTrue(SvgImageFormat.detect(Probe("\uFEFF<?xml version='1.0'?><!-- icon --><x:svg xmlns:x='http://www.w3.org/2000/svg'/>")))
        assertTrue(SvgImageFormat.detect(Probe("<!--" + " ".repeat(5000) + "--><svg/>")))
        assertFalse(SvgImageFormat.detect(Probe("<html><svg/></html>")))
        assertFalse(SvgImageFormat.detect(Probe("<svg xmlns='urn:other'/>")))
        val binary = Probe("GIF89a")
        assertFalse(SvgImageFormat.detect(binary))
        assertEquals(listOf(32), binary.prefixSizes)
    }

    private class Probe(text: String) : ImageProbe {
        val prefixSizes = mutableListOf<Int>()
        private val result = ByteArrayImageResult(text.encodeToByteArray())

        override val source = ImageSource(object : ImageInput {
            override val cacheKey = "svg-detection-test"
            override suspend fun fetch(context: ImageFetchContext): ImageInputResult = result
        })

        override suspend fun input(index: Int, cacheEncoded: Boolean): ImageInputResult = result

        override suspend fun readPrefix(index: Int, maxBytes: Int): ByteArray? {
            prefixSizes += maxBytes
            return result.readPrefix(maxBytes)
        }
    }
}
