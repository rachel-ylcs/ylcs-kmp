package love.yinlin.foundation.cryptography

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TestXXHash64 {
    @Test
    fun standardVectors() {
        val vectors = [
            byteArrayOf() to 0xef46db3751d8e999UL,
            "a".encodeToByteArray() to 0xd24ec4f1a98c6e5bUL,
            "abc".encodeToByteArray() to 0x44bc2cf5ad770999UL,
            "The quick brown fox jumps over the lazy dog".encodeToByteArray() to 0x0b242d361fda71bcUL,
            "123456789".encodeToByteArray() to 0x8cb841db40e6ae83UL,
            "a".repeat(100).encodeToByteArray() to 0x375041e8b1decfb3UL,
            ByteArray(256) { it.toByte() } to 0x1facbe8406cd904bUL,
        ]
        for ((data, expected) in vectors) assertEquals(expected.toLong(), XXHash64.hash(data))
    }

    @Test
    fun rangeMatchesSlicedInputAndRejectsInvalidBounds() {
        val data = ByteArray(700) { (it * 73 + 19).toByte() }
        for ([start, end] in [[0, 0], [0, 17], [3, 40], [7, 120], [100, 700]]) {
            assertEquals(XXHash64.hash(data.copyOfRange(start, end)), XXHash64.hash(data, start, end))
        }
        assertFailsWith<IndexOutOfBoundsException> { XXHash64.hash(data, 10, 9) }
        assertFailsWith<IndexOutOfBoundsException> { XXHash64.hash(data, -1, 10) }
        assertFailsWith<IndexOutOfBoundsException> { XXHash64.hash(data, 0, data.size + 1) }
    }
}
