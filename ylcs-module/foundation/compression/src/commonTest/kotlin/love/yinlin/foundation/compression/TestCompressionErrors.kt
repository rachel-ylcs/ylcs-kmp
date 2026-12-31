package love.yinlin.foundation.compression

import kotlin.random.Random
import kotlin.test.*
import love.yinlin.encoding.convert
import love.yinlin.foundation.compression.deflate.Deflate
import love.yinlin.foundation.compression.gzip.Gzip
import love.yinlin.foundation.compression.lz4.LZ4
import love.yinlin.foundation.compression.rle.RLE
import love.yinlin.foundation.compression.snappy.Snappy
import love.yinlin.foundation.compression.zlib.Zlib

class TestCompressionErrors {
    @Test
    fun truncatedInputUsesItsOwnExceptionInBothApis() {
        val cases = [
            RLE() to "00", LZ4() to "10", Snappy() to "80",
            Deflate() to "01", Zlib() to "78", Gzip() to "1f",
        ]
        for ([codec, hex] in cases) {
            val data = compressionHex(hex)
            assertFailsWith<CompressionException.TruncatedInput> { codec.decompress(data) }
            assertFailsWith<CompressionException.TruncatedInput> { codec.decompressPlaceable(data, ByteArray(64)) }
        }
        val error = assertFailsWith<CompressionException.TruncatedInput> { RLE().decompress(compressionHex("004201")) }
        assertEquals(3, error.offset)
        assertTrue(error.message.orEmpty().contains("byte 3"))
    }

    @Test
    fun malformedStreamsUseInvalidDataException() {
        val cases = [
            LZ4() to "1061000000", Snappy() to "0500610100", Snappy() to "01046162",
            Deflate() to "07", Deflate() to "0103000000616263", Deflate() to "030200",
            Zlib() to "7802", Gzip() to "0000",
        ]
        for ([codec, hex] in cases) {
            val data = compressionHex(hex)
            assertFailsWith<CompressionException.InvalidData> { codec.decompress(data) }
            assertFailsWith<CompressionException.InvalidData> { codec.decompressPlaceable(data, ByteArray(64)) }
        }
        val gzip = Gzip().compress([]).apply { this[3] = 0xE0.toByte() }
        assertFailsWith<CompressionException.InvalidData> { Gzip().decompress(gzip) }
    }

    @Test
    fun unsupportedMethodsAndPresetDictionariesUseTheirOwnException() {
        val cases = [
            Zlib() to compressionHex("7900"),
            Zlib() to compressionHex("7820"),
            Gzip() to Gzip().compress([]).apply { this[2] = 0 }
        ]
        for ([codec, data] in cases) {
            assertFailsWith<CompressionException.UnsupportedFormat> { codec.decompress(data) }
            assertFailsWith<CompressionException.UnsupportedFormat> { codec.decompressPlaceable(data, ByteArray(64)) }
        }
    }

    @Test
    fun damagedChecksumsAndGzipSizeAreDistinguished() {
        val source = "checksum".convert()
        val zlib = Zlib().compress(source).apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        assertEquals(zlib.size - 4, assertFailsWith<CompressionException.ChecksumMismatch> { Zlib().decompress(zlib) }.offset)
        assertFailsWith<CompressionException.ChecksumMismatch> { Zlib().decompressPlaceable(zlib, ByteArray(source.size), 0) }

        val gzip = Gzip().compress(source)
        val badCrc = gzip.copyOf().apply { this[size - 8] = (this[size - 8].toInt() xor 1).toByte() }
        assertEquals(gzip.size - 8, assertFailsWith<CompressionException.ChecksumMismatch> { Gzip().decompress(badCrc) }.offset)
        assertFailsWith<CompressionException.ChecksumMismatch> { Gzip().decompressPlaceable(badCrc, ByteArray(source.size)) }
        val badSize = gzip.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        assertFailsWith<CompressionException.InvalidData> { Gzip().decompress(badSize) }
        assertFailsWith<CompressionException.InvalidData> { Gzip().decompressPlaceable(badSize, ByteArray(source.size)) }
    }

    @Test
    fun snappyValidatesDeclaredSizesBeforeWritingOrAllocatingOutput() {
        val hugeLength = compressionHex("ffffffff07")
        assertFailsWith<CompressionException.OutputLimitExceeded> { Snappy().decompress(hugeLength) }
        assertFailsWith<CompressionException.OutputLimitExceeded> { Snappy().decompressPlaceable(hugeLength, ByteArray(64)) }
        assertFailsWith<CompressionException.InvalidData> { Snappy().decompress(compressionHex("ffffffff08")) }
        assertFailsWith<CompressionException.InvalidData> { Snappy().decompress(compressionHex("01")) }
        val dst = ByteArray(3) { 0x5A }
        assertFailsWith<CompressionException.OutputTooSmall> { Snappy().decompressPlaceable(compressionHex("040c01020304"), dst) }
        assertContentEquals(ByteArray(3) { 0x5A }, dst)
    }

    @Test
    fun rawDeflateAndZlibRejectTrailingData() {
        for (codec in [Deflate(), Zlib()]) {
            val encoded = codec.compress([]) + 0
            assertFailsWith<CompressionException.InvalidData> { codec.decompress(encoded) }
            assertFailsWith<CompressionException.InvalidData> { codec.decompressPlaceable(encoded, ByteArray(64)) }
        }
    }

    @Test
    fun malformedInputsNeverEscapeAsArrayOrArithmeticExceptions() {
        val random = Random(1952)
        val inputs = List(200) { random.nextBytes(random.nextInt(33)) }
        for (codec in compressionCodecs(512)) for (data in inputs) {
            try {
                assertTrue(codec.decompress(data).size <= 512)
            } catch (_: CompressionException) { }
            try {
                assertTrue(codec.decompressPlaceable(data, ByteArray(520), 4) in 0 .. 512)
            } catch (_: CompressionException) { }
        }
    }
}
