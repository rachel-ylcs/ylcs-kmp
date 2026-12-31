package love.yinlin.foundation.compression.zstandard

import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.PlatformCompressionFormat
import love.yinlin.foundation.compression.compressPlatform
import love.yinlin.foundation.compression.compressPlatformBytes

/**
 * Zstandard RFC 8878 帧编解码（无字典）
 *
 * 解码支持标准帧的 raw/RLE/compressed 块、Huffman 与 FSE、校验和及跳过帧
 *
 * 编码输出标准帧。通用编码器写入 raw/RLE 块
 */
class Zstandard(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : CompressionCodec {
    private companion object {
        const val MAGIC = 0xFD2FB528.toInt()
        const val BLOCK_MAX_SIZE = 128 * 1024
    }

    init {
        CompressionCodec.checkDecompressionLimit(maxDecompressedSize)
    }

    override fun maxCompressedSize(sourceSize: Int): Int {
        val chunks = (sourceSize.toLong() + BLOCK_MAX_SIZE - 1) / BLOCK_MAX_SIZE
        return CompressionCodec.compressedBound(sourceSize, 32L + chunks * 3L)
    }

    override fun compress(data: ByteArray): ByteArray = compressPlatformBytes(data, maxCompressedSize(data.size), PlatformCompressionFormat.Zstandard) { encode(data, it) }

    private fun writeHeader(output: CompressionOutput, size: Int) {
        output.writeIntLE(MAGIC)
        val fcsFlag: Int
        val fcsSize: Int

        when {
            size <= 0xFF -> {
                fcsFlag = 0
                fcsSize = 1
            }
            size <= 65791 -> {
                fcsFlag = 1
                fcsSize = 2
            }
            else -> {
                fcsFlag = 2
                fcsSize = 4
            }
        }

        // single segment flag + fcs flag; no checksum, no dictionary id.
        output.writeByte((fcsFlag shl 6) or 0x20)

        when (fcsSize) {
            1 -> output.writeByte(size)
            2 -> output.writeShortLE(size - 256)
            else -> output.writeIntLE(size)
        }
    }

    private fun writeSimpleBlockHeader(output: CompressionOutput, size: Int, last: Boolean, rle: Boolean) {
        val type = if (rle) 1 else 0
        val value = (size shl 3) or (type shl 1) or (if (last) 1 else 0)
        output.writeByte(value)
        output.writeByte(value ushr 8)
        output.writeByte(value ushr 16)
    }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        output.compressPlatform(
            source = src,
            format = PlatformCompressionFormat.Zstandard,
            bound = { maxCompressedSize(src.size) },
            fallback = { encode(src, it) }
        )
    }

    private fun encode(src: ByteArray, output: CompressionOutput) {
        writeHeader(output, src.size)

        if (src.isEmpty()) {
            writeSimpleBlockHeader(output, 0, last = true, rle = false)
            return
        }

        var position = 0

        while (position < src.size) {
            val length = minOf(BLOCK_MAX_SIZE, src.size - position)
            val last = position + length == src.size
            val firstByte = src[position]
            var allSame = true
            for (index in position + 1 ..< position + length) {
                if (src[index] != firstByte) {
                    allSame = false
                    break
                }
            }
            writeSimpleBlockHeader(output, length, last, allSame)
            if (allSame) output.writeByte(firstByte.toInt())
            else output.write(src, position, length)
            position += length
        }
    }

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        ZstdDecoder.decode(data, it)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        ZstdDecoder.decode(src, it)
    }
}
