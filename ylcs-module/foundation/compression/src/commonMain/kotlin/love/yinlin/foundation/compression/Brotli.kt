package love.yinlin.foundation.compression

/**
 * Brotli RFC 7932 编解码。
 *
 * 解码支持标准 Brotli 流（含静态字典与上下文建模）；编码使用合法的非压缩元块输出。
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

    override fun compress(data: ByteArray): ByteArray {
        val output = ByteArray(maxCompressedSize(data.size))
        val size = compressPlaceable(data, output)
        return if (size == output.size) output else output.copyOf(size)
    }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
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

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        BrotliDecoder.decode(data, it)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        BrotliDecoder.decode(src, it)
    }
}
