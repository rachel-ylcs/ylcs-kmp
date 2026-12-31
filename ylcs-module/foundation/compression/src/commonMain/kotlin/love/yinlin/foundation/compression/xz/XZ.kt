package love.yinlin.foundation.compression.xz

import love.yinlin.exception.catchingNull
import love.yinlin.foundation.checksum.crc32.CRC32
import love.yinlin.foundation.checksum.crc64.CRC64
import love.yinlin.foundation.compression.CompressionCodec
import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionInput
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.PlatformCompressionFormat
import love.yinlin.foundation.compression.compressPlatform
import love.yinlin.foundation.compression.compressPlatformBytes
import love.yinlin.foundation.compression.platformCompression

/**
 * XZ 容器 + LZMA2 单滤器编解码
 *
 * 解码支持标准 XZ 流、CRC32/CRC64/无校验、LZMA2 压缩与非压缩块以及串联的多个流
 *
 * 编码输出合法的单块 XZ 流。通用编码器写入 LZMA2 非压缩块
 */
class XZ(val maxDecompressedSize: Int = CompressionCodec.DEFAULT_DECOMPRESSION_LIMIT) : CompressionCodec {
    private companion object {
        val HEADER_MAGIC: ByteArray = [0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00]
        const val FOOTER_MAGIC_0 = 0x59
        const val FOOTER_MAGIC_1 = 0x5A
        const val CHECK_NONE = 0
        const val CHECK_CRC32 = 1
        const val CHECK_CRC64 = 4
        const val FILTER_LZMA2 = 0x21
        const val UNCOMPRESSED_CHUNK_MAX = 65536

        fun checkSize(type: Int): Int = when (type) {
            CHECK_NONE -> 0
            CHECK_CRC32 -> 4
            CHECK_CRC64 -> 8
            else -> throw CompressionException.UnsupportedFormat("Unsupported XZ integrity check type: $type")
        }
    }

    init {
        CompressionCodec.checkDecompressionLimit(maxDecompressedSize)
    }

    override fun maxCompressedSize(sourceSize: Int): Int {
        val chunks = (sourceSize.toLong() + UNCOMPRESSED_CHUNK_MAX - 1) / UNCOMPRESSED_CHUNK_MAX
        return CompressionCodec.compressedBound(sourceSize, 128L + chunks * 3L)
    }

    override fun compress(data: ByteArray): ByteArray = compressPlatformBytes(data, maxCompressedSize(data.size), PlatformCompressionFormat.Xz) { encode(data, it) }

    private fun writeStreamHeader(output: CompressionOutput) {
        output.write(HEADER_MAGIC, 0, HEADER_MAGIC.size)
        val flags = byteArrayOf(0x00, CHECK_CRC32.toByte())
        val crc = CRC32().update(flags, 0, flags.size).value
        output.write(flags, 0, flags.size)
        output.writeIntLE(crc)
    }

    private fun createBlockHeader(): ByteArray {
        val body = byteArrayOf(0x00, FILTER_LZMA2.toByte(), 0x01, 0x00)
        val size = 1 + body.size
        val padding = (4 - size % 4) % 4
        val header = ByteArray(size + padding + 4)
        header[0] = ((header.size / 4) - 1).toByte()
        body.copyInto(header, 1)
        val crc = CRC32().update(header, 0, header.size - 4).value
        header[header.size - 4] = crc.toByte()
        header[header.size - 3] = (crc ushr 8).toByte()
        header[header.size - 2] = (crc ushr 16).toByte()
        header[header.size - 1] = (crc ushr 24).toByte()
        return header
    }

    private fun writeVli(output: CompressionOutput, value: Long) {
        var remaining = value
        while (remaining >= 0x80) {
            output.writeByte(((remaining and 0x7F) or 0x80).toInt())
            remaining = remaining ushr 7
        }
        output.writeByte(remaining.toInt())
    }

    private fun writeIndexAndFooter(output: CompressionOutput, records: List<Pair<Long, Long>>, checkType: Int) {
        val indexStart = output.position
        output.writeByte(0x00)
        writeVli(output, records.size.toLong())
        for ([unpadded, uncompressed] in records) {
            writeVli(output, unpadded)
            writeVli(output, uncompressed)
        }
        while ((output.position - indexStart) % 4 != 0) output.writeByte(0)
        val crc = CRC32().update(output.bytes, indexStart, output.position).value
        output.writeIntLE(crc)
        val indexSize = output.position - indexStart

        val footerFlags = byteArrayOf(0x00, checkType.toByte())
        val footerBody = ByteArray(6)
        val backwardSize = indexSize / 4 - 1
        footerBody[0] = backwardSize.toByte()
        footerBody[1] = (backwardSize ushr 8).toByte()
        footerBody[2] = (backwardSize ushr 16).toByte()
        footerBody[3] = (backwardSize ushr 24).toByte()
        footerBody[4] = footerFlags[0]
        footerBody[5] = footerFlags[1]
        val footerCrc = CRC32().update(footerBody, 0, 6).value
        output.writeIntLE(footerCrc)
        output.write(footerBody, 0, 6)
        output.writeByte(FOOTER_MAGIC_0)
        output.writeByte(FOOTER_MAGIC_1)
    }

    override fun compressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset) { output ->
        output.compressPlatform(src, PlatformCompressionFormat.Xz, { maxCompressedSize(src.size) }) { encode(src, it) }
    }

    private fun encode(src: ByteArray, output: CompressionOutput) {
        writeStreamHeader(output)
        if (src.isEmpty()) {
            writeIndexAndFooter(output, [], CHECK_CRC32)
            return
        }

        val blockHeader = createBlockHeader()
        output.write(blockHeader, 0, blockHeader.size)
        val blockDataStart = output.position
        var position = 0
        var firstChunk = true
        while (position < src.size) {
            val length = minOf(UNCOMPRESSED_CHUNK_MAX, src.size - position)
            output.writeByte(if (firstChunk) 0x01 else 0x02)
            val lengthField = length - 1
            output.writeByte((lengthField ushr 8) and 0xFF)
            output.writeByte(lengthField and 0xFF)
            output.write(src, position, length)
            position += length
            firstChunk = false
        }

        output.writeByte(0x00)
        val compressedSize = output.position - blockDataStart
        val padding = (4 - compressedSize % 4) % 4
        repeat(padding) { output.writeByte(0x00) }

        val crc = CRC32().update(src, 0, src.size).value
        output.writeIntLE(crc)
        val unpaddedSize = blockHeader.size.toLong() + compressedSize + 4L
        writeIndexAndFooter(output, [unpaddedSize to src.size.toLong()], CHECK_CRC32)
    }

    private fun readVli(input: CompressionInput): Long {
        var result = 0L
        var shift = 0

        for (index in 0 ..< 9) {
            val byte = input.readByte()
            if (index == 8 && byte and 0x80 != 0) throw CompressionException.InvalidData("XZ variable length integer too long", input.position - 1)
            if (index > 0 && byte == 0) throw CompressionException.InvalidData("XZ non-canonical variable length integer", input.position - 1)
            result = result or ((byte and 0x7F).toLong() shl shift)
            if (byte and 0x80 == 0) return result
            shift += 7
        }

        throw CompressionException.InvalidData("XZ variable length integer too long", input.position)
    }

    private fun validateCrc32(bytes: ByteArray, start: Int, length: Int, reference: Int): Boolean {
        val crc = CRC32().update(bytes, start, start + length).value
        return bytes[reference].toInt() and 0xFF == crc and 0xFF &&
            bytes[reference + 1].toInt() and 0xFF == (crc ushr 8) and 0xFF &&
            bytes[reference + 2].toInt() and 0xFF == (crc ushr 16) and 0xFF &&
            bytes[reference + 3].toInt() and 0xFF == (crc ushr 24) and 0xFF
    }

    private fun readUShortBE(input: CompressionInput): Int = (input.readByte() shl 8) or input.readByte()

    private fun decodeLzma2(input: CompressionInput, output: CompressionOutput, dictSize: Long) {
        var lzma: LzmaDecoder? = null
        var needProps = true
        var needDictReset = true
        var dictStart = output.position

        while (true) {
            val control = input.readByte()
            if (control == 0x00) return

            if (control >= 0xE0 || control == 0x01) {
                needProps = true
                needDictReset = false
                dictStart = output.position
            }
            else if (needDictReset) throw CompressionException.InvalidData("XZ LZMA2 stream lacks dictionary reset", input.position - 1)

            if (control >= 0x80) {
                val uncompressedSize = ((control and 0x1F) shl 16) + readUShortBE(input) + 1
                val compressedSize = readUShortBE(input) + 1
                if (control >= 0xC0) {
                    needProps = false
                    val props = input.readByte()
                    if (props > 224) throw CompressionException.InvalidData("Invalid LZMA properties byte", input.position - 1)
                    val pb = props / 45
                    val remainder = props - pb * 45
                    val lp = remainder / 9
                    val lc = remainder - lp * 9
                    if (lc + lp > 4) throw CompressionException.InvalidData("Invalid LZMA lc/lp properties", input.position - 1)
                    val decoder = lzma ?: LzmaDecoder().also { lzma = it }
                    decoder.configure(lc, lp, pb)
                }
                else if (needProps) throw CompressionException.InvalidData("Missing LZMA properties in LZMA2 stream", input.position)
                else if (control >= 0xA0) {
                    val decoder = lzma ?: throw CompressionException.InvalidData("Missing LZMA state in LZMA2 stream", input.position)
                    decoder.reset()
                }
                else if (lzma == null) throw CompressionException.InvalidData("Missing LZMA state in LZMA2 stream", input.position)

                input.requireBytes(compressedSize)
                val finished = lzma!!.decode(input.bytes, input.position, compressedSize, uncompressedSize, output, dictStart, dictSize)
                if (!finished) throw CompressionException.InvalidData("Invalid LZMA2 chunk termination", input.position + compressedSize)
                input.position += compressedSize
            }
            else if (control <= 0x02) {
                val uncompressedSize = readUShortBE(input) + 1
                input.copyTo(output, uncompressedSize)
            }
            else throw CompressionException.InvalidData("Invalid LZMA2 control byte", input.position - 1)
        }
    }

    private fun decodeBlocksAndIndex(input: CompressionInput, output: CompressionOutput) {
        val header = ByteArray(12)
        for (index in 0 ..< 12) header[index] = input.readByte().toByte()

        for (index in HEADER_MAGIC.indices) {
            if (header[index] != HEADER_MAGIC[index]) throw CompressionException.UnsupportedFormat("Invalid XZ stream header magic", index)
        }

        if (!validateCrc32(header, 6, 2, 8)) throw CompressionException.InvalidData("XZ stream header CRC32 mismatch", 8)
        if (header[6].toInt() != 0) throw CompressionException.UnsupportedFormat("Unsupported XZ stream flags", 6)
        val checkType = header[7].toInt() and 0xFF
        if (checkType >= 0x10) throw CompressionException.UnsupportedFormat("Unsupported XZ stream flags", 7)
        val checkLength = checkSize(checkType)

        val records: MutableList<Pair<Long, Long>> = []

        while (true) {
            input.requireBytes(1)
            val first = input.bytes[input.position].toInt() and 0xFF
            if (first == 0) break
            input.skip(1)

            val headerSize = (first + 1) * 4
            val blockHeader = ByteArray(headerSize)
            blockHeader[0] = first.toByte()
            for (index in 1 ..< headerSize) blockHeader[index] = input.readByte().toByte()

            if (headerSize < 8 || !validateCrc32(blockHeader, 0, headerSize - 4, headerSize - 4)) {
                throw CompressionException.InvalidData("XZ block header CRC32 mismatch", input.position - 4)
            }

            val flags = blockHeader[1].toInt() and 0xFF
            if (flags and 0x3C != 0) throw CompressionException.UnsupportedFormat("Unsupported XZ block header flags", input.position - headerSize + 1)
            val filterCount = (flags and 0x03) + 1
            val headerInput = CompressionInput(blockHeader, 2, headerSize - 4)
            val compressedSizeInHeader = if (flags and 0x40 != 0) readVli(headerInput) else -1L
            val uncompressedSizeInHeader = if (flags and 0x80 != 0) readVli(headerInput) else -1L
            if (compressedSizeInHeader == 0L || compressedSizeInHeader > Int.MAX_VALUE.toLong()) throw CompressionException.InvalidData("Invalid XZ block compressed size")
            if (uncompressedSizeInHeader > Int.MAX_VALUE.toLong()) throw CompressionException.OutputLimitExceeded("XZ block uncompressed size is too large")

            var filterId = -1L
            var filterProps: ByteArray = []

            for (index in 0 ..< filterCount) {
                val id = readVli(headerInput)
                val propsSize = readVli(headerInput)
                if (propsSize < 0 || propsSize > headerInput.remaining.toLong()) throw CompressionException.InvalidData("Invalid XZ filter properties size")
                val props = ByteArray(propsSize.toInt())
                for (propIndex in props.indices) props[propIndex] = headerInput.readByte().toByte()
                if (index == 0) {
                    filterId = id
                    filterProps = props
                }
            }

            while (headerInput.remaining > 0) {
                if (headerInput.readByte() != 0) throw CompressionException.UnsupportedFormat("Non-zero XZ block header padding")
            }

            if (filterCount != 1 || filterId != FILTER_LZMA2.toLong()) throw CompressionException.UnsupportedFormat("Unsupported XZ filter chain")
            if (filterProps.size != 1) throw CompressionException.InvalidData("Invalid LZMA2 filter properties size")
            val dictProps = filterProps[0].toInt() and 0xFF
            if (dictProps > 40) throw CompressionException.InvalidData("Invalid LZMA2 dictionary properties")
            val dictSize = if (dictProps == 40) 0xFFFFFFFFL else (2 or (dictProps and 1)).toLong() shl (dictProps / 2 + 11)

            val dataStart = input.position
            val outputStart = output.position
            decodeLzma2(input, output, dictSize)
            val compressedSize = input.position - dataStart

            if (compressedSizeInHeader >= 0 && compressedSizeInHeader != compressedSize.toLong()) {
                throw CompressionException.InvalidData("XZ block compressed size mismatch", dataStart)
            }

            val blockUncompressed = output.position - outputStart
            if (uncompressedSizeInHeader >= 0 && uncompressedSizeInHeader != blockUncompressed.toLong()) {
                throw CompressionException.InvalidData("XZ block uncompressed size mismatch", dataStart)
            }

            val blockPadding = (4 - compressedSize % 4) % 4
            repeat(blockPadding) {
                if (input.readByte() != 0) throw CompressionException.InvalidData("Invalid XZ block padding")
            }

            when (checkType) {
                CHECK_NONE -> {}
                CHECK_CRC32 -> {
                    val expected = CRC32().update(output.bytes, outputStart, output.position).value
                    val actual = input.readByte() or (input.readByte() shl 8) or (input.readByte() shl 16) or (input.readByte() shl 24)
                    if (expected != actual) throw CompressionException.ChecksumMismatch("XZ CRC32 mismatch", input.position - 4)
                }
                CHECK_CRC64 -> {
                    val crc = CRC64()
                    crc.update(output.bytes, outputStart, output.position)
                    var actual = 0L
                    repeat(8) { index -> actual = actual or ((input.readByte().toLong() and 0xFF) shl (index * 8)) }
                    if (crc.value != actual) throw CompressionException.ChecksumMismatch("XZ CRC64 mismatch", input.position - 8)
                }
            }

            val unpaddedSize = headerSize.toLong() + compressedSize.toLong() + checkLength.toLong()
            records += unpaddedSize to blockUncompressed.toLong()
        }

        val indexStart = input.position
        if (input.readByte() != 0x00) throw CompressionException.InvalidData("Invalid XZ index indicator", indexStart)
        val recordCount = readVli(input)
        if (recordCount != records.size.toLong()) throw CompressionException.InvalidData("XZ index record count mismatch", indexStart)

        for ([storedUnpadded, storedUncompressed] in records) {
            val actualUnpadded = readVli(input)
            val actualUncompressed = readVli(input)
            if (actualUnpadded != storedUnpadded || actualUncompressed != storedUncompressed) {
                throw CompressionException.InvalidData("XZ index record mismatch", input.position)
            }
        }

        while ((input.position - indexStart) % 4 != 0) {
            if (input.readByte() != 0) throw CompressionException.InvalidData("Invalid XZ index padding")
        }

        val indexCrc = CRC32().update(input.bytes, indexStart, input.position).value
        val storedIndexCrc = input.readByte() or (input.readByte() shl 8) or (input.readByte() shl 16) or (input.readByte() shl 24)
        if (indexCrc != storedIndexCrc) throw CompressionException.ChecksumMismatch("XZ index CRC32 mismatch", input.position - 4)
        val indexSize = input.position - indexStart

        val footer = ByteArray(12)

        for (index in 0 ..< 12) {
            footer[index] = input.readByte().toByte()
        }

        if (footer[10].toInt() and 0xFF != FOOTER_MAGIC_0 || footer[11].toInt() and 0xFF != FOOTER_MAGIC_1) {
            throw CompressionException.InvalidData("Invalid XZ stream footer magic", input.position - 2)
        }

        if (!validateCrc32(footer, 4, 6, 0)) throw CompressionException.InvalidData("XZ stream footer CRC32 mismatch", input.position - 12)
        if (footer[8] != header[6] || footer[9] != header[7]) throw CompressionException.InvalidData("XZ stream footer flags mismatch", input.position - 4)
        val backwardSize = (footer[4].toLong() and 0xFF) or ((footer[5].toLong() and 0xFF) shl 8) or ((footer[6].toLong() and 0xFF) shl 16) or ((footer[7].toLong() and 0xFF) shl 24)
        if ((backwardSize + 1) * 4 != indexSize.toLong()) throw CompressionException.InvalidData("XZ stream footer backward size mismatch", input.position - 8)
    }

    private fun decodeCompactBlock(data: ByteArray, output: CompressionOutput, expected: Int): Int? = output.decodeExact(expected) { target, offset ->
        val blockInput = CompressionInput(data)
        val blockOutput = CompressionOutput(target, offset, expected)
        catchingNull {
            decodeBlocksAndIndex(blockInput, blockOutput)
            if (blockInput.remaining == 0 && blockOutput.size == expected) data.size else null
        }
    }

    private fun decode(input: CompressionInput, output: CompressionOutput) {
        val data = input.bytes
        if (data.size >= 32 && output.remainingCapacity > data.size) {
            val backend = platformCompression(PlatformCompressionFormat.Xz)
            if (backend != null) {
                val expected = platformBlockSize(data)
                if (expected != null) {
                    // Long matches in compact XZ blocks are faster with bulk copying.
                    if (data.size <= 512 && expected >= 48 * 1024 && decodeCompactBlock(data, output, expected) != null) return
                    if (output.decodePlatform(backend, data, 0, data.size, expected) != null) return
                }
            }
        }

        var firstStream = true
        while (input.remaining > 0) {
            if (!firstStream) {
                var padding = 0
                while (input.remaining > 0 && input.bytes[input.position].toInt() == 0) {
                    input.position++
                    padding++
                }
                if (padding % 4 != 0) throw CompressionException.InvalidData("Invalid XZ stream padding", input.position - padding)
                if (input.remaining == 0) break
            }
            decodeBlocksAndIndex(input, output)
            firstStream = false
        }

        if (firstStream) throw CompressionException.TruncatedInput("Missing XZ stream", 0)
    }

    private fun platformBlockSize(data: ByteArray): Int? {
        val footer = data.size - 12
        if (data[footer + 10].toInt() != FOOTER_MAGIC_0 || data[footer + 11].toInt() != FOOTER_MAGIC_1) return null
        if (data[6].toInt() != 0) return null

        val check = data[7].toInt()
        if (check != CHECK_NONE && check != CHECK_CRC32 && check != CHECK_CRC64) return null

        val backwardSize = CompressionInput(data, footer + 4).readIntLE().toUInt().toLong()
        val indexOffset = footer - (backwardSize + 1) * 4
        if (indexOffset < 20 || footer - indexOffset < 8) return null

        val index = CompressionInput(data, indexOffset.toInt(), footer - 4)
        val headerEnd = 12 + ((data[12].toUByte().toInt() + 1) * 4)
        val flags = data[13].toInt()
        if (headerEnd > indexOffset || flags and 0x3F != 0) return null

        val header = CompressionInput(data, 14, headerEnd - 4)
        return catchingNull {
            if (index.readByte() != 0 || readVli(index) != 1L) return null
            val unpadded = readVli(index)
            if (unpadded !in 1L .. Int.MAX_VALUE.toLong() || 12 + ((unpadded + 3) and -4L) != indexOffset) return null
            val expected = readVli(index)
            if (expected !in (data.size.toLong() + 1) .. Int.MAX_VALUE.toLong()) return null
            if (flags and 0x40 != 0) readVli(header)
            if (flags and 0x80 != 0) readVli(header)
            if (readVli(header) != FILTER_LZMA2.toLong() || readVli(header) != 1L) return null
            expected.toInt()
        }
    }

    override fun decompress(data: ByteArray): ByteArray = CompressionOutput.decompressBytes(maxDecompressedSize) {
        decode(CompressionInput(data), it)
    }

    override fun decompressPlaceable(src: ByteArray, dst: ByteArray, dstOffset: Int): Int = CompressionOutput.writeInto(src, dst, dstOffset, maxDecompressedSize) {
        decode(CompressionInput(src), it)
    }
}
