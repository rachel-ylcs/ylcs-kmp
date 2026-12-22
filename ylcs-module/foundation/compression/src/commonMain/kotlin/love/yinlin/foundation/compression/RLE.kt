package love.yinlin.foundation.compression

import kotlinx.io.Sink
import love.yinlin.io.IncrementalSession

/** PackBits 字节游程编码 */
class RLE(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : IncrementalCompressionCodec {
    init {
        CompressionCodec.checkDecompressionLimit(maxDecompressedSize)
    }

    override fun maxCompressedSize(sourceSize: Int): Int = CompressionCodec.compressedBound(sourceSize, (sourceSize.toLong() + 127) / 128)

    override fun compress(data: ByteArray): ByteArray {
        val output = ByteArray(maxCompressedSize(data.size))
        val size = compressPlaceable(data, output)
        return if (size == output.size) output else output.copyOf(size)
    }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        var position = 0
        while (position < src.size) position = encodePacket(src, position, src.size, output)
    }

    private fun encodePacket(src: ByteArray, begin: Int, inputEnd: Int, output: CompressionWriter): Int {
        var position = begin
        val value = src[position]
        var end = position + 1
        val runEnd = minOf(inputEnd.toLong(), position.toLong() + 128).toInt()
        while (end < runEnd && src[end] == value) end++
        if (end - position >= 3) {
            output.writeByte(257 - (end - position))
            output.writeByte(value.toInt())
            position = end
        }
        else {
            position = end

            val scanEnd = minOf(runEnd, inputEnd - 2)
            while (position < scanEnd) {
                if (src[position] == src[position + 1] && src[position] == src[position + 2]) break
                position++
            }
            if (position >= scanEnd) position = runEnd
            output.writeByte(position - begin - 1)
            output.write(src, begin, position - begin)
        }
        return position
    }

    private suspend fun decode(input: CompressionStreamInput, output: CompressionDecodeOutput) {
        while (true) {
            val control = input.readOrEnd()
            when {
                control < 0 -> return
                control < 128 -> input.copyTo(output, control + 1)
                control > 128 -> output.fill(input.readByte(), 257 - control)
                // 0x80 是 PackBits 的空操作。
            }
        }
    }

    private inner class EncodeSession(output: CompressionSinkOutput) : CompressionEncodeSession(output) {
        // 128 字节的包及随后两个字节，用于判断字面量末尾是否开始新游程。
        private val buffer = ByteArray(4096)
        private var buffered = 0

        override fun encode(data: ByteArray, start: Int, end: Int) {
            var cursor = start
            while (cursor < end) {
                val count = minOf(end - cursor, buffer.size - buffered)
                data.copyInto(buffer, buffered, cursor, cursor + count)
                buffered += count
                cursor += count

                var position = 0
                while (buffered - position >= 130) position = encodePacket(buffer, position, buffered, output)
                buffer.copyInto(buffer, 0, position, buffered)
                buffered -= position
            }
        }

        override fun complete() {
            var position = 0
            while (position < buffered) position = encodePacket(buffer, position, buffered, output)
        }
    }

    override fun newCompressor(output: Sink): IncrementalSession<ByteArray, Unit> = EncodeSession(CompressionSinkOutput(output))

    override fun newDecompressor(output: Sink): IncrementalSession<ByteArray, Unit> =
        CompressionDecodeSession(CompressionSinkOutput(output, maxDecompressedSize), ::decode)

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        decodeOnce(data, it, ::decode)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        decodeOnce(src, it, ::decode)
    }
}
