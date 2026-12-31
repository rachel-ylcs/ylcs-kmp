package love.yinlin.foundation.compression

import kotlin.random.Random
import kotlin.test.*
import love.yinlin.foundation.compression.brotli.Brotli
import love.yinlin.foundation.compression.xz.XZ
import love.yinlin.foundation.compression.zstandard.Zstandard

class TestModernCompressionFormats {
    @Test
    fun xzRoundTripsAcrossEncoderDictionarySizes() {
        val codec = XZ()
        for (size in [2048, 4096, 4097, 16384, 16385, 65536, 65537]) {
            val source = ByteArray(size) { (it % 53).toByte() }
            val encoded = codec.compress(source)
            assertTrue(encoded.size <= codec.maxCompressedSize(size))
            assertDecoded(codec, encoded, source)
            val tooSmall = ByteArray(5) { 0x5A }
            assertFailsWith<CompressionException.OutputTooSmall> { codec.compressPlaceable(source, tooSmall, 1) }
            assertContentEquals(ByteArray(5) { 0x5A }, tooSmall)
            val destination = ByteArray(encoded.size + 2) { 0x5A }
            assertEquals(encoded.size, codec.compressPlaceable(source, destination, 1))
            assertContentEquals(encoded, destination.copyOfRange(1, destination.lastIndex))
            assertEquals(0x5A.toByte(), destination.first())
            assertEquals(0x5A.toByte(), destination.last())
        }
    }

    @Test
    fun compactXzBlocksPreserveOffsetsAndValidation() {
        val encoded = compressionHex("fd377a585a0000016922de36020021010c0000008f98419ce0ffff00775d00000052500a84f99bb28021a969d627e03e065a5f048d53d404ba39570509c15524de9db871593160a1a569f948f3d3b73d35bb33148b809f189bd8072982900af2a84cfced6fb4010cc104da1e550cd266b2b02caaf5f6067ad5cf0c7798ed69d1903c4a083d07647bcb29d44d95cb916617fb10e7000000004f4789d400018f0180800400df33d3793e300d8b020000000001595a")
        val expected = ByteArray(65536) { (it % 43).toByte() }
        val codec = XZ()
        assertDecoded(codec, encoded, expected)
        assertFailsWith<CompressionException.OutputLimitExceeded> { XZ(expected.size - 1).decompress(encoded) }
        val checksum = encoded.size - 28
        encoded[checksum] = (encoded[checksum].toInt() xor 1).toByte()
        assertFailsWith<CompressionException.ChecksumMismatch> { codec.decompress(encoded) }
    }

    @Test
    fun compressionSamplingRecognizesRepeatedBinaryRecordsAndTrailingText() {
        val record = Random(638).nextBytes(1024)
        val repeated = ByteArray(65536) { record[it % record.size] }
        assertTrue(hasRepeatedCompressionWords(repeated))
        val mixed = Random(573).nextBytes(65536)
        assertFalse(hasRepeatedCompressionWords(mixed))
        val suffix = "payload ".repeat(128).encodeToByteArray()
        suffix.copyInto(mixed, mixed.size - suffix.size)
        assertTrue(hasRepeatedCompressionWords(mixed))
        assertTrue(hasRepeatedCompressionWords(ByteArray(2048)))
    }

    @Test
    fun decodesExternalXzBrotliAndZstandardFixtures() {
        for ([name, fixture] in TestModernFixtures.xz) {
            val payload = this@TestModernCompressionFormats.checkNotNull(TestModernFixtures.payloads[name.substringBefore('_')])
            assertDecoded(XZ(), compressionHex(fixture), payload)
        }
        for ([name, fixture] in TestModernFixtures.brotli) {
            val payload = this@TestModernCompressionFormats.checkNotNull(TestModernFixtures.payloads[name.substringBefore('_')])
            assertDecoded(Brotli(), compressionHex(fixture), payload)
        }
        for ([name, fixture] in TestModernFixtures.zstd) {
            val payload = this@TestModernCompressionFormats.checkNotNull(TestModernFixtures.payloads[name.substringBefore('_')])
            assertDecoded(Zstandard(), compressionHex(fixture), payload)
        }
    }

    @Test
    fun emptyEncodingsAreStandardStreams() {
        val cases = [
            XZ() to TestModernFixtures.xz.getValue("empty_4"),
            Brotli() to "a101",
        ]
        for ([codec, hex] in cases) {
            val encoded = compressionHex(hex)
            assertDecoded(codec, encoded, [])
        }
        assertDecoded(Zstandard(), compressionHex(TestModernFixtures.zstd.getValue("empty_1")), [])
    }

    @Test
    fun zstandardDecodesEachFrameAtItsOwnOffset() {
        val firstPattern = Random(123).nextBytes(1008)
        val secondPattern = Random(456).nextBytes(1008)
        val first = ByteArray(33000) { firstPattern[it % firstPattern.size] }
        val second = ByteArray(69000) { secondPattern[it % secondPattern.size] }
        val codec = Zstandard()
        val skippableFrame: ByteArray = [0x50, 0x2A, 0x4D, 0x18, 2, 0, 0, 0, 0x6A, 0x42]
        val encoded = codec.compress(first) + skippableFrame + codec.compress(second)
        val expected = first + second
        assertDecoded(codec, encoded, expected)
        assertFailsWith<CompressionException.OutputLimitExceeded> { Zstandard(expected.size - 1).decompress(encoded) }
    }

    @Test
    fun zstandardPreservesAllEighteenBitsOfTheCompressedLiteralsSize() {
        val size = 128 * 1024
        val streamBytes = size / 32 + 1
        val compressedLiteralsSize = 2 + 6 + 4 * streamBytes
        val blockSize = 5 + compressedLiteralsSize + 1
        val output = CompressionOutput(ByteArray(12 + blockSize), 0, Int.MAX_VALUE)
        output.writeIntLE(0xFD2FB528.toInt())
        output.writeByte(0xA0) // Single segment with a four-byte frame content size.
        output.writeIntLE(size)
        val blockHeader = (blockSize shl 3) or 5 // Last block, compressed.
        output.writeShortLE(blockHeader)
        output.writeByte(blockHeader ushr 16)
        val literalsHeader = (compressedLiteralsSize.toLong() shl 22) or (size.toLong() shl 4) or 14L
        output.writeIntLE(literalsHeader.toInt())
        output.writeByte((literalsHeader ushr 32).toInt())
        output.writeByte(128) // Two symbols of weight one, with the last weight inferred.
        output.writeByte(0x10)
        repeat(3) { output.writeShortLE(streamBytes) }
        repeat(4) {
            output.fill(0, streamBytes - 1)
            output.writeByte(1) // End marker following a stream of zero codes.
        }
        output.writeByte(0) // No sequences.
        assertDecoded(Zstandard(), output.toByteArray(), ByteArray(size))
    }

    @Test
    fun brotliRequiresTheEntireInputAndAnExactOutputLimit() {
        val pattern = Random(789).nextBytes(1008)
        val source = ByteArray(70117) { pattern[it % pattern.size] }
        val encoded = Brotli().compress(source)
        assertDecoded(Brotli(source.size), encoded, source)
        assertFailsWith<CompressionException.OutputLimitExceeded> { Brotli(source.size - 1).decompress(encoded) }
        assertFailsWith<CompressionException.InvalidData> { Brotli().decompress(encoded + 0.toByte()) }
    }

    private fun checkNotNull(value: ByteArray?): ByteArray = value ?: error("Missing fixture payload")
}
