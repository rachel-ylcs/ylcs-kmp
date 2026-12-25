package love.yinlin.foundation.compression

import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import love.yinlin.io.IncrementalSession
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TestIncrementalCompression {
    private val codecs: List<IncrementalCompressionCodec> = [RLE(), Deflate(), Zlib(), Gzip()]

    private fun transform(
        session: IncrementalSession<ByteArray, Unit>,
        input: ByteArray,
        chunkSize: Int,
    ) {
        session.use {
            var cursor = 0
            while (cursor < input.size) {
                val end = minOf(cursor + chunkSize, input.size)
                it.update(input, cursor, end)
                cursor = end
            }
            it.finish()
        }
    }

    @Test
    fun streamingAndOneShotInteroperateAcrossBlocksAndPartialInputs() {
        val random = Random(19).nextBytes(65535)
        val data = random + ByteArray(70000) { ((it % 4096) / 37).toByte() }
        for (codec in codecs) {
            for (input in [byteArrayOf(), data]) {
                val output = Buffer()
                transform(codec.newCompressor(output), input, 137)
                val compressed = output.readByteArray()
                assertContentEquals(input, codec.decompress(compressed), codec.toString())
                transform(codec.newDecompressor(output), compressed, 31)
                assertContentEquals(input, output.readByteArray(), codec.toString())
                transform(codec.newDecompressor(output), codec.compress(input), 1)
                assertContentEquals(input, output.readByteArray(), codec.toString())
            }
        }
    }

    @Test
    fun dynamicTreesAndChecksumsCanCrossEveryInputBoundary() {
        val fixture = compressionHex("edcacb1182301400c0565e0554930640837f03d1a850bdb4c1cc9e77d339c7dc2e875b0cb57c9f31965f5cdb637a45f9e41aef8deffdbac4b19cba48b22ccbb22ccbb22ccbb22ccbb22ccbb22ccbb22ccbb22ccbb2bccffc07")
        val reference = "The quick brown fox jumps over the lazy dog. ".repeat(200).encodeToByteArray()
        val decoded = Buffer()
        transform(Deflate().newDecompressor(decoded), fixture, 1)
        assertContentEquals(reference, decoded.readByteArray())

        val gzip = Gzip()
        val first = ByteArray(9000) { 7 }
        val second = ByteArray(1100) { 8 }
        val members = gzip.compress(first) + gzip.compress(second)
        transform(gzip.newDecompressor(decoded), members, 1)
        assertContentEquals(first + second, decoded.readByteArray())
        assertFailsWith<CompressionOutputLimitExceededException> {
            transform(Gzip(maxDecompressedSize = first.size).newDecompressor(decoded), members, 3)
        }
    }

    @Test
    fun finalizationDistinguishesTruncationAndCorruptionAndAbortsSafely() {
        val gzip = Gzip()
        val input = ByteArray(8193) { it.toByte() }
        val compressed = gzip.compress(input)
        val output = Buffer()
        gzip.newDecompressor(output).use {
            it.update(compressed, 0, compressed.size - 1)
            assertEquals(input.size.toLong(), output.size)
            assertFailsWith<CompressionTruncatedInputException> { it.finish() }
            assertFailsWith<IllegalStateException> { it.update(compressed, 0, compressed.size) }
        }
        val corrupt = compressed.copyOf()
        corrupt[corrupt.size - 8] = (corrupt[corrupt.size - 8].toInt() xor 1).toByte()
        assertFailsWith<CompressionChecksumMismatchException> {
            transform(gzip.newDecompressor(Buffer()), corrupt, 1)
        }
        val abandoned = gzip.newCompressor(Buffer())
        abandoned.update(input, 0, input.size)
        abandoned.close()
        abandoned.close()
        assertFailsWith<IllegalStateException> { abandoned.finish() }
    }

    @Test
    fun compressionAndDecompressionEmitBeforeFinish() {
        val input = ByteArray(70000) { (it % 24).toByte() }
        for (codec in codecs) {
            val compressed = Buffer()
            val decoded = Buffer()
            codec.newCompressor(compressed).use { encoder ->
                codec.newDecompressor(decoded).use { decoder ->
                    encoder.update(input, 0, input.size)
                    assertTrue(compressed.size > 0)
                    val v1 = compressed.readByteArray()
                    decoder.update(v1, 0, v1.size)
                    assertTrue(decoded.size > 0)
                    encoder.finish()
                    val v2 = compressed.readByteArray()
                    decoder.update(v2, 0, v2.size)
                    decoder.finish()
                }
            }
            assertContentEquals(input, decoded.readByteArray())
        }
    }
}
