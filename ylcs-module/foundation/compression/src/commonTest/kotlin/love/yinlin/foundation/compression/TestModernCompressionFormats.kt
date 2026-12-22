package love.yinlin.foundation.compression

import kotlin.test.Test

class TestModernCompressionFormats {
    @Test
    fun decodesExternalXzBrotliAndZstandardFixtures() {
        for ((name, fixture) in TestModernFixtures.xz) {
            val payload = CheckNotNull(TestModernFixtures.payloads[name.substringBefore('_')])
            assertDecoded(XZ(), compressionHex(fixture), payload)
        }
        for ((name, fixture) in TestModernFixtures.brotli) {
            val payload = CheckNotNull(TestModernFixtures.payloads[name.substringBefore('_')])
            assertDecoded(Brotli(), compressionHex(fixture), payload)
        }
        for ((name, fixture) in TestModernFixtures.zstd) {
            val payload = CheckNotNull(TestModernFixtures.payloads[name.substringBefore('_')])
            assertDecoded(Zstandard(), compressionHex(fixture), payload)
        }
    }

    @Test
    fun emptyEncodingsAreStandardStreams() {
        val cases = [
            XZ() to TestModernFixtures.xz.getValue("empty_4"),
            Brotli() to "a101",
        ]
        for ((codec, hex) in cases) {
            val encoded = compressionHex(hex)
            assertDecoded(codec, encoded, [])
        }
        assertDecoded(Zstandard(), compressionHex(TestModernFixtures.zstd.getValue("empty_1")), [])
    }

    private fun CheckNotNull(value: ByteArray?): ByteArray = value ?: error("Missing fixture payload")
}
