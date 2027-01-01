package love.yinlin.compose.image.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ImageContentKeyTest {
    @Test
    fun keepsLegacyKeysForCompleteBlocksAndPartialWords() {
        val expected = mapOf(
            3 to "62ecb03dd1cd8928d1cd8928",
            4 to "79583edf4e7266874e726687",
            7 to "d2c6ffe9ce2b683962a73275",
            12 to "9d70c30f99e03dc5a64728c7",
            15 to "f7400546238f0360965ea915",
            16 to "abb89837694d0d383f6045cd",
            17 to "ddf0ede13ffc3740dc30d7b0",
            29 to "efe11a54cdc5e434c1d698f8",
            31 to "e4c6ce6104aa238a798115e4",
        )

        for ([size, key] in expected) {
            assertEquals(key, ImageContentKey.hash(ByteArray(size) { (255 - it).toByte() }), "size=$size")
        }
    }
}
