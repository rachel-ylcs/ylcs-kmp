package love.yinlin.foundation.compression.lz4

import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionInput
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.PlatformCompressionFormat
import love.yinlin.foundation.compression.compressPlatform
import love.yinlin.foundation.compression.compressPlatformBytes
import love.yinlin.foundation.compression.platformCompression
import love.yinlin.io.ByteArrayIO
import love.yinlin.io.Endian
import love.yinlin.lang.forever

/** LZ4 原始块格式（非 LZ4 Frame）。无长度头或校验和，优先用于高速压缩 */
class LZ4(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : CompressionCodec {
    companion {
        internal fun hashShift(sourceSize: Int): Int = (sourceSize - 1).countLeadingZeroBits().coerceIn(16, 24)

        internal fun matchLength(io: ByteArrayIO, previous: Int, current: Int, limit: Int): Int {
            var length = 4
            val maxLength = limit - current

            while (maxLength - length >= 8) {
                val difference = io.readLong(previous + length, Endian.LITTLE) xor io.readLong(current + length, Endian.LITTLE)
                if (difference != 0L) return length + difference.countTrailingZeroBits() / 8
                length += 8
            }

            while (length < maxLength && io.bytes[previous + length] == io.bytes[current + length]) length++
            return length
        }
    }

    init {
        CompressionCodec.checkDecompressionLimit(maxDecompressedSize)
    }

    override fun maxCompressedSize(sourceSize: Int): Int = CompressionCodec.compressedBound(sourceSize, sourceSize.toLong() / 255 + 16)

    private fun writeLength(output: CompressionOutput, length: Int) {
        var remaining = length
        while (remaining >= 255) {
            output.writeByte(255)
            remaining -= 255
        }
        output.writeByte(remaining)
    }

    override fun compress(data: ByteArray): ByteArray = compressPlatformBytes(data, maxCompressedSize(data.size), PlatformCompressionFormat.Lz4) { encode(data, it) }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        output.compressPlatform(src, PlatformCompressionFormat.Lz4, { maxCompressedSize(src.size) }) { encode(src, it) }
    }

    private fun encode(src: ByteArray, output: CompressionOutput) {
        val io = ByteArrayIO(src)
        var anchor = 0
        var position = 0

        // LZ4 要求最后 5 个字节是字面量，最后一个匹配至少从倒数第 12 个字节开始
        val matchLimit = src.size - 5
        val searchLimit = src.size - 12
        if (searchLimit >= 0) {
            val shift = hashShift(src.size)
            val table = IntArray(1 shl (32 - shift))

            while (position <= searchLimit) {
                val word = io.readInt(position, Endian.LITTLE)
                val hash = (word * -1640531535) ushr shift
                val candidate = table[hash] - 1
                table[hash] = position + 1
                if (candidate < 0 || position - candidate > 65535 || io.readInt(candidate, Endian.LITTLE) != word) {
                    position++
                    continue
                }

                val length = matchLength(io, candidate, position, matchLimit)
                val literalLength = position - anchor
                output.writeByte((minOf(literalLength, 15) shl 4) or minOf(length - 4, 15))
                if (literalLength >= 15) writeLength(output, literalLength - 15)
                output.write(src, anchor, literalLength)
                output.writeShortLE(position - candidate)
                if (length >= 19) writeLength(output, length - 19)

                position += length
                anchor = position

                // 更新匹配尾部即可，避免为长匹配逐字节重建哈希表
                val p2 = (io.readInt(position - 2, Endian.LITTLE) * -1640531535) ushr shift
                val p1 = (io.readInt(position - 1, Endian.LITTLE) * -1640531535) ushr shift
                table[p2] = position - 1
                table[p1] = position
            }
        }

        val literalLength = src.size - anchor
        output.writeByte(minOf(literalLength, 15) shl 4)
        if (literalLength >= 15) writeLength(output, literalLength - 15)
        output.write(src, anchor, literalLength)
    }

    private fun readLength(input: CompressionInput, initial: Int): Int {
        var length = initial
        if (initial == 15) {
            do {
                val extra = input.readByte()
                if (length > Int.MAX_VALUE - extra) throw CompressionException.InvalidData("LZ4 length overflow", offset = input.position - 1)
                length += extra
            } while (extra == 255)
        }
        return length
    }

    private inline fun readSequences(
        data: ByteArray,
        literals: (Int, Int) -> Unit,
        match: (Int, Int) -> Unit,
    ) {
        val input = CompressionInput(data)
        if (input.remaining == 0) throw CompressionException.TruncatedInput("Missing LZ4 token", 0)

        forever {
            val token = input.readByte()
            val literalLength = readLength(input, token ushr 4)
            val start = input.position
            input.skip(literalLength)
            literals(start, literalLength)
            if (input.remaining == 0) return

            val distance = input.readShortLE()
            val length = readLength(input, token and 15)
            if (length > Int.MAX_VALUE - 4) throw CompressionException.InvalidData("LZ4 match length overflow", offset = input.position)
            match(distance, length + 4)
            if (input.remaining == 0) throw CompressionException.TruncatedInput("Missing final LZ4 literal sequence", input.position)
        }
    }

    private fun decode(data: ByteArray, output: CompressionOutput) {
        val backend = if (data.size >= 512) platformCompression(PlatformCompressionFormat.Lz4) else null

        if (backend != null) {
            var size = 0
            var matches = 0

            readSequences(data, { _, count ->
                if (count > Int.MAX_VALUE - size) throw CompressionException.OutputLimitExceeded("LZ4 output exceeds the supported size")
                size += count
                output.checkSize(size)
            }, { distance, count ->
                if (distance !in 1 .. size) throw CompressionException.InvalidData("Invalid match distance")
                if (count > Int.MAX_VALUE - size) throw CompressionException.OutputLimitExceeded("LZ4 output exceeds the supported size")
                size += count
                output.checkSize(size)
                matches++
            })

            // A few long overlapping matches are cheaper as bulk copies in Kotlin.
            if (matches >= 16 && output.decodePlatform(backend, data, 0, data.size, size) != null) return
            output.reserve(size)
        }

        readSequences(data, { start, count -> output.write(data, start, count) }, { distance, count -> output.copyMatch(distance, count) })
    }

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        decode(data, it)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        decode(src, it)
    }
}
