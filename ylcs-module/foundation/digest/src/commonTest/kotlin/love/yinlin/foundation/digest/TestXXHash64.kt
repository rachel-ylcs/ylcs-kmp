package love.yinlin.foundation.digest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import love.yinlin.foundation.digest.xxhash64.XXHash64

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
        for ([data, expected] in vectors) assertEquals(expected.toLong(), XXHash64.hash(data))
    }

    @Test
    fun sessionRangeMatchesSlicedInput() {
        val data = ByteArray(700) { (it * 73 + 19).toByte() }
        for ([start, end] in [[0, 0], [0, 17], [3, 40], [7, 120], [100, 700]]) {
            val actual = XXHash64.newDigest().use {
                it.update(data, start, end)
                it.finish()
            }
            assertEquals(XXHash64.hash(data.copyOfRange(start, end)), actual)
        }
    }

    @Test
    fun stringOverloadMatchesUtf8Bytes() {
        val text = "Rachel 银临🍵茶舍"
        assertEquals(XXHash64.hash(text), XXHash64.hash(text.encodeToByteArray()))
    }

    @Test
    fun incrementalSessionsMatchOneShotAcrossSlices() {
        val data = ByteArray(700) { (it * 73 + 19).toByte() }
        for (chunk in [1, 7, 8, 15, 16, 31, 32, 33, 64]) {
            XXHash64.newDigest().use { session ->
                var position = 0
                while (position < data.size) {
                    val end = minOf(position + chunk, data.size)
                    session.update(data, position, end)
                    position = end
                }
                assertEquals(XXHash64.hash(data), session.finish())
            }
        }
        XXHash64.newDigest().use { session ->
            assertEquals(XXHash64.hash(byteArrayOf()), session.finish())
        }
    }

    @Test
    fun incrementalSessionsAreIndependentAndRejectInvalidState() {
        val data = ByteArray(400) { (it * 31).toByte() }
        val other = ByteArray(259) { (it * 7).toByte() }
        XXHash64.newDigest().use { first ->
            XXHash64.newDigest().use { second ->
                assertFailsWith<IllegalArgumentException> { first.update(data, 10, 9) }
                assertFailsWith<IllegalArgumentException> { first.update(data, 0, data.size + 1) }
                first.update(data, 0, 137)
                second.update(other, 0, 128)
                first.update(data, 137, data.size)
                second.update(other, 128, other.size)
                assertEquals(XXHash64.hash(data), first.finish())
                assertEquals(XXHash64.hash(other), second.finish())
                assertFailsWith<IllegalStateException> { first.update(data, 0, data.size) }
                assertFailsWith<IllegalStateException> { second.finish() }
            }
        }
        XXHash64.newDigest().use { session ->
            assertFailsWith<IllegalArgumentException> { session.update(data, -1, 10) }
        }
    }
}
