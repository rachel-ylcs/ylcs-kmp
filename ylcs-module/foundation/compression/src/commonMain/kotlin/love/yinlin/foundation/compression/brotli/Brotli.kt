package love.yinlin.foundation.compression.brotli

import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.PlatformCompressionFormat
import love.yinlin.foundation.compression.compressPlatform
import love.yinlin.foundation.compression.compressPlatformBytes
import love.yinlin.foundation.compression.platformCompression

/**
 * Brotli RFC 7932 编解码
 *
 * 解码支持标准 Brotli 流（含静态字典与上下文建模）。通用编码器写入非压缩元块
 */
class Brotli(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : CompressionCodec {
    private companion object {
        const val META_BLOCK_MAX = 65536
    }

    init {
        CompressionCodec.checkDecompressionLimit(maxDecompressedSize)
    }

    private class BitWriter(private val output: CompressionOutput) {
        private var accumulator = 0
        private var bitCount = 0

        fun writeBits(value: Int, count: Int) {
            accumulator = accumulator or ((value and ((1 shl count) - 1)) shl bitCount)
            bitCount += count
            while (bitCount >= 8) {
                output.writeByte(accumulator)
                accumulator = accumulator ushr 8
                bitCount -= 8
            }
        }

        fun align() {
            if (bitCount != 0) {
                output.writeByte(accumulator)
                accumulator = 0
                bitCount = 0
            }
        }
    }

    override fun maxCompressedSize(sourceSize: Int): Int {
        val chunks = (sourceSize.toLong() + META_BLOCK_MAX - 1) / META_BLOCK_MAX
        return CompressionCodec.compressedBound(sourceSize, 8L + chunks * 3L)
    }

    override fun compress(data: ByteArray): ByteArray = compressPlatformBytes(data, maxCompressedSize(data.size), PlatformCompressionFormat.Brotli) { encode(data, it) }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        output.compressPlatform(
            source = src,
            format = PlatformCompressionFormat.Brotli,
            bound = { maxCompressedSize(src.size) },
            fallback = { encode(src, it) }
        )
    }

    private fun encode(src: ByteArray, output: CompressionOutput) {
        val writer = BitWriter(output)
        writer.writeBits(0, 1) // window bits = 16
        var position = 0

        while (position < src.size) {
            val length = minOf(META_BLOCK_MAX, src.size - position)
            writer.writeBits(0, 1) // ISLAST = 0
            writer.writeBits(0, 2) // MNIBBLES = 4
            val encodedLength = length - 1
            for (index in 0 ..< 4) writer.writeBits(encodedLength ushr (index * 4), 4)
            writer.writeBits(1, 1) // ISUNCOMPRESSED = 1
            writer.align()
            output.write(src, position, length)
            position += length
        }

        writer.writeBits(1, 1) // ISLAST = 1
        writer.writeBits(1, 1) // ISLASTEMPTY = 1
        writer.align()
    }

    private fun decode(data: ByteArray, output: CompressionOutput) {
        if (data.size >= 512 && (data[0].toInt() and 15 != 0 || data[2].toInt() and 16 == 0)) {
            val decoded = platformCompression(PlatformCompressionFormat.Brotli)?.decode(data, output.remainingCapacity)
            if (decoded != null) {
                output.writeDecodedPlatform(decoded)
                return
            }
        }
        BrotliDecoder.decode(data, output)
    }

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        decode(data, it)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        decode(src, it)
    }
}
