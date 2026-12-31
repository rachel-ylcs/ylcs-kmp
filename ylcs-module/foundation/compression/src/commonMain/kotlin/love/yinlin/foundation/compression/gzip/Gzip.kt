package love.yinlin.foundation.compression.gzip

import kotlinx.io.Sink
import kotlinx.io.writeIntLe
import kotlinx.io.writeShortLe
import love.yinlin.bit.anyFlag
import love.yinlin.foundation.checksum.crc32.CRC32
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
import love.yinlin.lang.loop

/** RFC 1952 Gzip：支持可选头字段、头部 CRC16、CRC32/ISIZE 和串联成员 */
class Gzip(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : IncrementalCompressionCodec {
    private val deflate = Deflate(maxDecompressedSize)

    override fun maxCompressedSize(sourceSize: Int): Int = CompressionCodec.compressedBound(deflate.maxCompressedSize(sourceSize), 18)

    override fun compress(data: ByteArray): ByteArray {
        val output = ByteArray(maxCompressedSize(data.size))
        val size = compressPlaceable(data, output)
        return if (size == output.size) output else output.copyOf(size)
    }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        writeHeader(output)
        deflate.encode(src, output)
        output.writeIntLE(CRC32().calculate(src))
        output.writeIntLE(src.size)
    }

    private fun writeHeader(output: CompressionOutput) {
        output.writeShortLE(0x8B1F)
        output.writeByte(8)
        output.writeByte(0)
        output.writeIntLE(0) // MTIME 固定为 0
        output.writeByte(0)
        output.writeByte(255) // 未指定 OS
    }

    private fun writeHeader(output: Sink) {
        output.writeShortLe(0x8B1F.toShort())
        output.writeByte(8)
        output.writeByte(0)
        output.writeIntLe(0)
        output.writeByte(0)
        output.writeByte(255.toByte())
    }

    private suspend fun readHeaderByte(input: CompressionStreamInput, checksum: CRC32?): Int {
        val byte = input.readByte()
        checksum?.update(byte.toByte())
        return byte
    }

    private suspend fun decode(input: CompressionStreamInput, output: CompressionDecodeOutput) {
        val crc32 = CRC32()
        var first = input.readByte()

        do {
            val headerStart = input.position - 1
            val second = input.readByte()
            if ((first or (second shl 8)) != 0x8B1F) throw CompressionException.InvalidData("Invalid Gzip signature", offset = headerStart)
            val method = input.readByte()
            if (method != 8) throw CompressionException.UnsupportedFormat("Unsupported Gzip compression method", headerStart + 2)
            val flags = input.readByte()
            if (flags.anyFlag(0xE0)) throw CompressionException.InvalidData("Reserved Gzip flags", offset = headerStart + 3)
            val headerChecksum = if (flags.anyFlag(2)) crc32 else null
            headerChecksum?.update(first.toByte(), second.toByte(), method.toByte())?.update(flags.toByte())
            repeat(6) { readHeaderByte(input, headerChecksum) }

            if (flags.anyFlag(4)) {
                val low = readHeaderByte(input, headerChecksum)
                val size = low or (readHeaderByte(input, headerChecksum) shl 8)
                repeat(size) { readHeaderByte(input, headerChecksum) }
            }

            if (flags.anyFlag(8)) {
                loop { readHeaderByte(input, headerChecksum) != 0 }
            }

            if (flags.anyFlag(16)) {
                loop { readHeaderByte(input, headerChecksum) != 0 }
            }

            if (headerChecksum != null) {
                val crc = headerChecksum.reset() and 0xFFFF
                val offset = input.position
                if (input.readShortLE() != crc) throw CompressionException.ChecksumMismatch("Gzip header CRC16 mismatch", offset)
            }

            val begin = output.size
            output.startChecksum { bytes, start, end -> crc32.update(bytes, start, end) }
            deflate.decode(input, output)
            output.finishChecksum()

            val trailer = input.position
            val crc = input.readInt(Endian.LITTLE)
            val size = input.readInt(Endian.LITTLE)
            if (crc != crc32.reset()) throw CompressionException.ChecksumMismatch("Gzip CRC32 mismatch", trailer)
            if (size != output.size - begin) throw CompressionException.InvalidData("Gzip ISIZE mismatch", offset = trailer + 4)

            first = input.readOrEnd()
        } while (first >= 0)
    }

    override fun newCompressor(output: Sink): IncrementalSession<ByteArray, Unit> {
        val crc32 = CRC32()
        return deflate.newWrappedCompressor(
            output,
            ::writeHeader,
            { bytes, start, end -> crc32.update(bytes, start, end) },
            { writer, size ->
                writer.writeIntLe(crc32.value)
                writer.writeIntLe(size)
            },
        )
    }

    override fun newDecompressor(output: Sink): IncrementalSession<ByteArray, Unit> = CompressionDecodeSession(CompressionSinkOutput(output, maxDecompressedSize), ::decode)

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        CompressionDecodeSession.decodeOnce(data, it, ::decode)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        CompressionDecodeSession.decodeOnce(src, it, ::decode)
    }
}
