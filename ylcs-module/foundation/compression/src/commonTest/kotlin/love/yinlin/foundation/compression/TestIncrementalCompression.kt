package love.yinlin.foundation.compression

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.io.Buffer
import kotlinx.io.RawSink
import kotlinx.io.buffered
import kotlinx.io.readByteArray
import love.yinlin.foundation.compression.deflate.Deflate
import love.yinlin.foundation.compression.deflate.DeflateEncodeSession
import love.yinlin.foundation.compression.gzip.Gzip
import love.yinlin.foundation.compression.rle.RLE
import love.yinlin.foundation.compression.zlib.Zlib
import love.yinlin.io.IncrementalSession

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
        assertFailsWith<CompressionException.OutputLimitExceeded> {
            transform(Gzip(maxDecompressedSize = first.size).newDecompressor(decoded), members, 3)
        }
    }

    @Test
    fun finalizationDistinguishesTruncationAndCorruptionAndAbortsSafely() {
        val gzip = Gzip()
        val input = ByteArray(8193) { it.toByte() }
        val compressed = gzip.compress(input)
        val output = Buffer()
        val truncatedSize = compressed.size - 1
        gzip.newDecompressor(output).use {
            it.update(compressed, 0, truncatedSize)
            assertEquals(input.size.toLong(), output.size)
            assertEquals(truncatedSize, assertFailsWith<CompressionException.TruncatedInput> { it.finish() }.offset)
            assertFailsWith<IllegalStateException> { it.update(compressed, 0, compressed.size) }
        }
        val corrupt = compressed.copyOf()
        corrupt[corrupt.size - 8] = (corrupt[corrupt.size - 8].toInt() xor 1).toByte()
        assertFailsWith<CompressionException.ChecksumMismatch> {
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

    @Test
    fun compressionLeavesTheCallerInControlOfTheSink() {
        val input = "caller-owned sink".encodeToByteArray()
        for (codec in codecs) {
            val encoded = Buffer()
            val raw = object : RawSink {
                override fun write(source: Buffer, byteCount: Long) = encoded.write(source, byteCount)
                override fun flush() = Unit
                override fun close() = Unit
            }
            raw.buffered().use { sink ->
                transform(codec.newCompressor(sink), input, 3)
                assertEquals(0L, encoded.size)
                sink.flush()
                assertContentEquals(codec.compress(input), encoded.readByteArray())
            }
        }
    }

    @Test
    fun deflateFamilyAcceptsReusedInputAndPreservesDestinationRanges() {
        val input = Random(1951).nextBytes(131071)
        for (codec in [Deflate(), Zlib(), Gzip()]) {
            val compressed = Buffer()
            val scratch = ByteArray(4098)
            codec.newCompressor(compressed).use { session ->
                for (start in input.indices step 4096) {
                    val end = minOf(start + 4096, input.size)
                    input.copyInto(scratch, 1, start, end)
                    session.update(scratch, 1, end - start + 1)
                    scratch.fill(0)
                }
                session.finish()
            }
            val destination = ByteArray(input.size + 4) { 0x2A }
            assertEquals(input.size, codec.decompressPlaceable(compressed.readByteArray(), destination, 2))
            assertContentEquals(input, destination.copyOfRange(2, destination.size - 2))
            assertEquals(0x2A.toByte(), destination[1])
            assertEquals(0x2A.toByte(), destination[destination.lastIndex])

            val bound = codec.maxCompressedSize(input.size)
            val encoded = ByteArray(bound + 4) { 0x2A }
            val size = codec.compressPlaceable(input, encoded, 2)
            assertTrue(size <= bound)
            assertEquals(0x2A.toByte(), encoded[1])
            assertEquals(0x2A.toByte(), encoded[2 + size])
            assertContentEquals(input, codec.decompress(encoded.copyOfRange(2, 2 + size)))
        }
    }

    @Test
    fun portableDeflateMatchesAcrossStoredBlockBoundary() {
        val stored = Random(1951).nextBytes(65535)
        // Repeating the tail gives the second block matches in the preceding stored block.
        val repeated = stored.copyOfRange(stored.size - 16384, stored.size)
        val plain = stored + repeated + repeated
        val deflate = Deflate()
        val encoded = Buffer()
        transform(DeflateEncodeSession(encoded, deflate), plain, 8191)
        val compressed = encoded.readByteArray()
        assertEquals(0, compressed[0].toInt() and 7)
        assertTrue(compressed.size < stored.size + repeated.size / 2)
        assertContentEquals(plain, deflate.decompress(compressed))
        transform(deflate.newDecompressor(encoded), compressed, 8191)
        assertContentEquals(plain, encoded.readByteArray())
    }

    @Test
    fun storedDeflateArrayChecksLastBlockAndOutputLimit() {
        val plain = Random(1951).nextBytes(65536)
        val deflate = Deflate(plain.size)
        val compressed = deflate.compress(plain)
        assertEquals(0, compressed[0].toInt() and 7)
        assertContentEquals(plain, deflate.decompress(compressed))
        assertFailsWith<CompressionException.OutputLimitExceeded> {
            Deflate(plain.size - 1).decompress(compressed)
        }
        assertFailsWith<CompressionException.TruncatedInput> {
            deflate.decompress(compressed.copyOf(compressed.size - 1))
        }
    }
}
