package love.yinlin.foundation.compression.zlib

import kotlinx.io.Sink
import love.yinlin.bit.anyFlag
import love.yinlin.foundation.checksum.adler32.Adler32
import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.CompressionDecodeOutput
import love.yinlin.foundation.compression.CompressionDecodeSession
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.CompressionSinkOutput
import love.yinlin.foundation.compression.CompressionStreamInput
import love.yinlin.foundation.compression.IncrementalCompressionCodec
import love.yinlin.foundation.compression.deflate.Deflate
import love.yinlin.io.Endian
import love.yinlin.io.IncrementalSession

/** RFC 1950 Zlib：Deflate + Adler-32。支持标准窗口大小，不支持预置字典 */
class Zlib(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : IncrementalCompressionCodec {
    private val deflate = Deflate(maxDecompressedSize)

    override fun maxCompressedSize(sourceSize: Int): Int = CompressionCodec.compressedBound(deflate.maxCompressedSize(sourceSize), 6)

    override fun compress(data: ByteArray): ByteArray {
        val output = ByteArray(maxCompressedSize(data.size))
        val size = compressPlaceable(data, output)
        return if (size == output.size) output else output.copyOf(size)
    }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        writeHeader(output)
        deflate.encode(src, output)
        output.writeIntBE(Adler32().calculate(src))
    }

    private fun writeHeader(output: CompressionOutput) {
        output.writeByte(0x78)
        output.writeByte(0x01)
    }

    private fun writeHeader(output: Sink) {
        output.writeByte(0x78)
        output.writeByte(0x01)
    }

    private suspend fun decode(input: CompressionStreamInput, output: CompressionDecodeOutput) {
        val method = input.readByte()
        val flags = input.readByte()

        if (method and 15 != 8 || method ushr 4 > 7) throw CompressionException.UnsupportedFormat("Unsupported Zlib compression method", 0)
        if (((method shl 8) or flags) % 31 != 0) throw CompressionException.InvalidData("Invalid Zlib header check", offset = 1)
        if (flags.anyFlag(0x20)) throw CompressionException.UnsupportedFormat("Zlib preset dictionaries are not supported", 1)

        val adler32 = Adler32()
        output.startChecksum { bytes, start, end -> adler32.update(bytes, start, end) }
        deflate.decode(input, output, windowSize = 1 shl ((method ushr 4) + 8))
        output.finishChecksum()
        val trailer = input.position

        if (input.readInt(Endian.BIG) != adler32.value) throw CompressionException.ChecksumMismatch("Zlib Adler-32 mismatch", trailer)

        val end = input.position
        if (input.readOrEnd() >= 0) throw CompressionException.InvalidData("Trailing data after Zlib stream", offset = end)
    }

    override fun newCompressor(output: Sink): IncrementalSession<ByteArray, Unit> {
        val adler32 = Adler32()
        return deflate.newWrappedCompressor(
            output,
            ::writeHeader,
            { bytes, start, end -> adler32.update(bytes, start, end) },
            { writer, _ -> writer.writeInt(adler32.value) },
        )
    }

    override fun newDecompressor(output: Sink): IncrementalSession<ByteArray, Unit> =
        CompressionDecodeSession(CompressionSinkOutput(output, maxDecompressedSize), ::decode)

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        CompressionDecodeSession.decodeOnce(data, it, ::decode)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        CompressionDecodeSession.decodeOnce(src, it, ::decode)
    }
}
