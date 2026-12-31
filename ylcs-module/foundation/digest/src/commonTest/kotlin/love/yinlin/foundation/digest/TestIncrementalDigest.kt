package love.yinlin.foundation.digest

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import love.yinlin.encoding.convert
import love.yinlin.foundation.digest.md5.MD5
import love.yinlin.foundation.digest.rachel.RachelDigest
import love.yinlin.foundation.digest.sha2.SHA2
import love.yinlin.foundation.digest.sha3.SHA3
import love.yinlin.foundation.digest.sm3.SM3

class TestIncrementalDigest {
    private fun <D> digestCase(digest: D): Pair<ByteDigest, IncrementalDigest<ByteArray, ByteArray>> where D : ByteDigest, D : IncrementalDigest<ByteArray, ByteArray> = digest to digest

    @Test
    fun digestSessionsAreIndependentAndAcceptSlicedInput() {
        val digests = buildList {
            add(digestCase(MD5()))
            add(digestCase(MD5(half = true)))
            add(digestCase(SM3()))
            for (type in SHA2.BitType.entries) add(digestCase(SHA2(type)))
            for (type in SHA3.BitType.entries) add(digestCase(SHA3(type)))
        }
        val data = ByteArray(400) { (it * 31).toByte() }
        val other = ByteArray(259) { (it * 7).toByte() }
        val chunk = ByteArray(9)
        for ([digest, factory] in digests) {
            factory.newDigest().use { first ->
                factory.newDigest().use { second ->
                    assertFailsWith<IllegalArgumentException> { first.update(data, 10, 9) }
                    first.update(data, 0, 137)
                    second.update(other, 0, 128)
                    assertContentEquals(digest.encode(byteArrayOf()), factory.newDigest().use { it.finish() })
                    for (index in 137 ..< data.size) {
                        chunk[1] = data[index]
                        first.update(chunk, 1, 2)
                    }
                    chunk.fill(0)
                    second.update(other, 128, other.size)
                    assertContentEquals(digest.encode(data), first.finish())
                    assertContentEquals(digest.encode(other), second.finish())
                    assertFailsWith<IllegalStateException> { first.update(data, 0, data.size) }
                    assertFailsWith<IllegalStateException> { second.finish() }
                }
            }
            val abandoned = factory.newDigest()
            abandoned.update(data, 0, data.size)
            abandoned.close()
            abandoned.close()
            assertFailsWith<IllegalStateException> { abandoned.finish() }
        }
    }

    @Test
    fun stringDigestKeepsByteSemanticsAcrossChunkBoundaries() {
        val text = "Rachel 银临🍵茶舍"
        val bytes = text.convert()
        assertEquals(RachelDigest.encode(text), RachelDigest.encode(bytes))
        RachelDigest.newDigest().use {
            for (index in bytes.indices) it.update(bytes, index, index + 1)
            assertEquals(RachelDigest.encode(text), it.finish())
        }
    }
}
