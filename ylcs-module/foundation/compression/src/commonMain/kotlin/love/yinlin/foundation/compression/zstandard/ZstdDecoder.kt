package love.yinlin.foundation.compression.zstandard

import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionOutput
import love.yinlin.foundation.compression.PlatformCompressionFormat
import love.yinlin.foundation.compression.platformCompression
import love.yinlin.foundation.digest.xxhash64.XXHash64

/**
 * Zstandard RFC 8878 解码器实现（不支持预置字典）
 */
internal object ZstdDecoder {
    private const val MAGIC = 0xFD2FB528.toInt()
    private const val MAGIC_SKIPPABLE_MASK = 0xFFFFFFF0.toInt()
    private const val MAGIC_SKIPPABLE = 0x184D2A50
    private const val BLOCK_MAX_SIZE = 128 * 1024
    private const val MAX_HUFFMAN_BITS = 11

    private val LL_BASE: IntArray = [
        0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15,
        16, 18, 20, 22, 24, 28, 32, 40, 48, 64, 128, 256, 512, 1024, 2048, 4096,
        8192, 16384, 32768, 65536,
    ]
    private val LL_BITS: IntArray = [
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        1, 1, 1, 1, 2, 2, 3, 3, 4, 6, 7, 8, 9, 10, 11, 12,
        13, 14, 15, 16,
    ]
    private val ML_BASE: IntArray = [
        3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18,
        19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34,
        35, 37, 39, 41, 43, 47, 51, 59, 67, 83, 99, 131, 259, 515, 1027, 2051,
        4099, 8195, 16387, 32771, 65539,
    ]
    private val ML_BITS: IntArray = [
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        1, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 7, 8, 9, 10, 11,
        12, 13, 14, 15, 16,
    ]
    private val LL_DEFAULT_NORM: IntArray = [
        4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1,
        2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 1, 1, 1, 1, 1,
        -1, -1, -1, -1,
    ]
    private val ML_DEFAULT_NORM: IntArray = [
        1, 4, 3, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1,
        -1, -1, -1, -1, -1,
    ]
    private val OF_DEFAULT_NORM: IntArray = [
        1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1,
    ]

    private fun highBit(value: Int): Int = 31 - value.countLeadingZeroBits()

    private class FseTable(val accuracyLog: Int, val symbol: IntArray, val numBits: IntArray, val baseline: IntArray) {
        companion object {
            fun rle(symbol: Int): FseTable = FseTable(0, [symbol], [0], [0])
        }
    }

    private class ReverseBitReader(private val data: ByteArray, private val sourceOffset: Int, length: Int) {
        private var cursor: Int

        init {
            if (length <= 0) throw CompressionException.TruncatedInput("Empty Zstandard bitstream", sourceOffset)
            val last = data[sourceOffset + length - 1].toInt() and 0xFF
            if (last == 0) throw CompressionException.InvalidData("Zstandard bitstream has no end marker", sourceOffset + length - 1)

            var high = 7
            while ((last ushr high) and 1 == 0) high--
            cursor = (length - 1) * 8 + high - 1
        }

        val remainingBits: Int get() = cursor + 1

        private fun bitValue(index: Int): Int {
            val byteIndex = sourceOffset + (index ushr 3)
            return (data[byteIndex].toInt() ushr (index and 7)) and 1
        }

        fun peekBits(count: Int): Int {
            var result = 0

            for (index in 0 ..< count) {
                result = result shl 1
                val position = cursor - index
                if (position >= 0) result = result or bitValue(position)
            }

            return result
        }

        fun readBits(count: Int): Int {
            if (count == 0) return 0
            if (count > remainingBits) throw CompressionException.TruncatedInput("Truncated Zstandard bitstream")
            var result = 0
            for (_ in 0 ..< count) {
                result = (result shl 1) or bitValue(cursor)
                cursor--
            }
            return result
        }

        fun skipBits(count: Int) {
            if (count > remainingBits) throw CompressionException.TruncatedInput("Truncated Zstandard bitstream")
            cursor -= count
        }
    }

    private class ForwardBits(private val data: ByteArray, private val start: Int, private val end: Int) {
        var bitPosition = 0
            private set

        fun peekBits(count: Int): Int {
            var result = 0
            for (index in 0 ..< count) {
                val absoluteBit = bitPosition + index
                val byteIndex = start + (absoluteBit ushr 3)
                val bit = if (byteIndex < end) (data[byteIndex].toInt() ushr (absoluteBit and 7)) and 1 else 0
                result = result or (bit shl index)
            }
            return result
        }

        fun readBits(count: Int): Int {
            val result = peekBits(count)
            bitPosition += count
            return result
        }

        fun skipBits(count: Int) {
            bitPosition += count
        }

        val bytesConsumed: Int get() = (bitPosition + 7) ushr 3
    }

    private class NCount(val counts: IntArray, val maxSymbol: Int, val accuracyLog: Int, val bytesConsumed: Int)

    private class HuffmanTable(val accuracyLog: Int, val symbols: IntArray, val numBits: IntArray)

    private class FrameState {
        val rep = intArrayOf(1, 4, 8)
        var llTable: FseTable? = null
        var ofTable: FseTable? = null
        var mlTable: FseTable? = null
        var huffmanTable: HuffmanTable? = null
    }

    private val llPredefined: FseTable by lazy { buildFseTable(LL_DEFAULT_NORM, 6, LL_DEFAULT_NORM.size - 1) }
    private val mlPredefined: FseTable by lazy { buildFseTable(ML_DEFAULT_NORM, 6, ML_DEFAULT_NORM.size - 1) }
    private val ofPredefined: FseTable by lazy { buildFseTable(OF_DEFAULT_NORM, 5, OF_DEFAULT_NORM.size - 1) }

    private fun buildFseTable(counts: IntArray, accuracyLog: Int, maxSymbol: Int): FseTable {
        val tableSize = 1 shl accuracyLog
        val symbols = IntArray(tableSize)
        val symbolNext = IntArray(maxSymbol + 1)
        var highThreshold = tableSize - 1

        for (symbol in 0 .. maxSymbol) {
            val count = counts[symbol]
            when {
                count == -1 -> {
                    symbols[highThreshold--] = symbol
                    symbolNext[symbol] = 1
                }
                count > 0 -> symbolNext[symbol] = count
            }
        }

        val step = (tableSize ushr 1) + (tableSize ushr 3) + 3
        val mask = tableSize - 1
        var position = 0

        for (symbol in 0 .. maxSymbol) {
            val count = counts[symbol]
            if (count > 0) {
                repeat(count) {
                    symbols[position] = symbol
                    position = (position + step) and mask
                    while (position > highThreshold) position = (position + step) and mask
                }
            }
        }

        if (position != 0) throw CompressionException.InvalidData("Invalid Zstandard FSE distribution")
        val numBits = IntArray(tableSize)
        val baseline = IntArray(tableSize)

        for (index in 0 ..< tableSize) {
            val symbol = symbols[index]
            val nextState = symbolNext[symbol]++
            val bits = accuracyLog - highBit(nextState)
            if (bits < 0) throw CompressionException.InvalidData("Invalid Zstandard FSE state")
            numBits[index] = bits
            baseline[index] = (nextState shl bits) - tableSize
        }

        return FseTable(accuracyLog, symbols, numBits, baseline)
    }

    private fun readFseNCount(data: ByteArray, start: Int, end: Int, maxSymbolValue: Int, maxAccuracyLog: Int): NCount {
        if (start >= end) throw CompressionException.TruncatedInput("Missing Zstandard FSE table description", start)
        val bits = ForwardBits(data, start, end)
        val accuracyLog = bits.readBits(4) + 5
        if (accuracyLog > maxAccuracyLog || accuracyLog > 15) throw CompressionException.InvalidData("Zstandard FSE accuracy log too large", start)
        val counts = IntArray(maxSymbolValue + 1)
        var remaining = (1 shl accuracyLog) + 1
        var threshold = 1 shl accuracyLog
        var nbBits = accuracyLog + 1
        var symbol = 0
        var previousZero = false

        while (remaining > 1) {
            if (previousZero) {
                var next = symbol
                while (true) {
                    val value = bits.readBits(2)
                    if (value == 3) next += 3
                    else {
                        next += value
                        break
                    }
                }
                if (next > maxSymbolValue) throw CompressionException.InvalidData("Zstandard FSE symbol count too large", start)
                while (symbol < next) counts[symbol++] = 0
            }

            if (symbol > maxSymbolValue) throw CompressionException.InvalidData("Zstandard FSE symbol count too large", start)

            val maximum = (2 * threshold - 1) - remaining
            val value = bits.peekBits(nbBits)
            val count: Int

            if ((value and (threshold - 1)) < maximum) {
                count = value and (threshold - 1)
                bits.skipBits(nbBits - 1)
            }
            else {
                val wide = value and (2 * threshold - 1)
                count = if (wide >= threshold) wide - maximum else wide
                bits.skipBits(nbBits)
            }

            val probability = count - 1
            if (probability >= 0) remaining -= probability
            else remaining += probability

            counts[symbol++] = probability
            previousZero = probability == 0

            if (remaining < threshold) {
                if (remaining <= 1) break
                nbBits = highBit(remaining) + 1
                threshold = 1 shl (nbBits - 1)
            }
        }

        if (remaining != 1) throw CompressionException.InvalidData("Invalid Zstandard FSE distribution", start)

        val bytes = bits.bytesConsumed
        if (start + bytes > end) throw CompressionException.TruncatedInput("Truncated Zstandard FSE table description", start)

        return NCount(counts, symbol - 1, accuracyLog, bytes)
    }

    private fun decodeFseWeights(data: ByteArray, start: Int, end: Int): IntArray {
        val count = readFseNCount(data, start, end, 255, 6)
        var maximumSymbol = count.maxSymbol

        if (maximumSymbol > 11) {
            var check = 0
            while (check <= maximumSymbol) {
                if (count.counts[check] != 0) throw CompressionException.InvalidData("Zstandard Huffman weight exceeds 11")
                check++
            }
            maximumSymbol = 11
        }

        val table = buildFseTable(count.counts, count.accuracyLog, maximumSymbol)
        val bitStart = start + count.bytesConsumed
        val bitLength = end - bitStart
        if (bitLength <= 0) throw CompressionException.TruncatedInput("Missing Zstandard Huffman weight bitstream", bitStart)

        val reader = ReverseBitReader(data, bitStart, bitLength)
        val stateBits = count.accuracyLog
        var state1 = reader.readBits(stateBits)
        var state2 = reader.readBits(stateBits)
        val weights = IntArray(255)
        var size = 0

        while (true) {
            if (size >= weights.size) throw CompressionException.InvalidData("Too many Zstandard Huffman weights")
            weights[size++] = table.symbol[state1]
            val bits1 = table.numBits[state1]

            if (bits1 > reader.remainingBits) {
                if (size >= weights.size) throw CompressionException.InvalidData("Too many Zstandard Huffman weights")
                weights[size++] = table.symbol[state2]
                break
            }

            state1 = table.baseline[state1] + reader.readBits(bits1)
            if (size >= weights.size) throw CompressionException.InvalidData("Too many Zstandard Huffman weights")
            weights[size++] = table.symbol[state2]
            val bits2 = table.numBits[state2]

            if (bits2 > reader.remainingBits) {
                if (size >= weights.size) throw CompressionException.InvalidData("Too many Zstandard Huffman weights")
                weights[size++] = table.symbol[state1]
                break
            }

            state2 = table.baseline[state2] + reader.readBits(bits2)
        }

        return weights.copyOf(size)
    }

    private fun buildHuffmanTable(data: ByteArray, start: Int, end: Int): Pair<HuffmanTable, Int> {
        if (start >= end) throw CompressionException.TruncatedInput("Missing Zstandard Huffman tree description", start)
        val first = data[start].toInt() and 0xFF
        val weights: IntArray
        var consumed: Int

        if (first >= 128) {
            val count = first - 127
            val byteCount = (count + 1) / 2
            if (start + 1 + byteCount > end) throw CompressionException.TruncatedInput("Truncated Zstandard Huffman weights", start)
            weights = IntArray(count + 1)
            for (index in 0 ..< count) {
                val byte = data[start + 1 + index / 2].toInt() and 0xFF
                weights[index] = if (index % 2 == 0) byte ushr 4 else byte and 0x0F
            }
            consumed = 1 + byteCount
        }
        else {
            if (start + 1 + first > end) throw CompressionException.TruncatedInput("Truncated Zstandard Huffman weights", start)
            val decompressed = decodeFseWeights(data, start + 1, start + 1 + first)
            weights = IntArray(decompressed.size + 1)
            decompressed.copyInto(weights)
            consumed = 1 + first
        }

        val oSize = weights.size - 1
        if (oSize > 255) throw CompressionException.InvalidData("Zstandard Huffman alphabet too large")
        var weightTotal = 0

        for (index in 0 ..< oSize) {
            val weight = weights[index]
            if (weight > MAX_HUFFMAN_BITS) throw CompressionException.InvalidData("Zstandard Huffman weight too large")
            if (weight > 0) weightTotal += 1 shl (weight - 1)
        }

        if (weightTotal == 0) throw CompressionException.InvalidData("Zstandard Huffman tree is empty")

        val accuracyLog = highBit(weightTotal) + 1
        if (accuracyLog > MAX_HUFFMAN_BITS) throw CompressionException.InvalidData("Zstandard Huffman code length too large")

        val total = 1 shl accuracyLog
        val rest = total - weightTotal
        if (rest <= 0 || (rest and (rest - 1)) != 0) throw CompressionException.InvalidData("Invalid Zstandard Huffman weight total")
        weights[oSize] = highBit(rest) + 1
        val symbolCount = oSize + 1

        val rankCount = IntArray(accuracyLog + 1)

        for (index in 0 ..< symbolCount) {
            val weight = weights[index]
            if (weight > accuracyLog) throw CompressionException.InvalidData("Zstandard Huffman weight out of range")
            rankCount[weight]++
        }

        if (rankCount[1] < 2 || rankCount[1] % 2 != 0) throw CompressionException.InvalidData("Invalid Zstandard Huffman tree")

        val rankStart = IntArray(accuracyLog + 1)
        var nextStart = 0

        for (weight in 0 .. accuracyLog) {
            rankStart[weight] = nextStart
            nextStart += rankCount[weight]
        }

        val sorted = IntArray(symbolCount)
        val cursor = rankStart.copyOf()

        for (symbol in 0 ..< symbolCount) {
            sorted[cursor[weights[symbol]]++] = symbol
        }

        val tableSize = 1 shl accuracyLog
        val tableSymbols = IntArray(tableSize)
        val tableBits = IntArray(tableSize)
        var tableIndex = 0
        var symbolIndex = rankCount[0]

        for (weight in 1 .. accuracyLog) {
            val length = 1 shl (weight - 1)
            val bits = accuracyLog + 1 - weight
            repeat(rankCount[weight]) {
                val symbol = sorted[symbolIndex++]
                repeat(length) {
                    tableSymbols[tableIndex] = symbol
                    tableBits[tableIndex] = bits
                    tableIndex++
                }
            }
        }

        if (tableIndex != tableSize) throw CompressionException.InvalidData("Invalid Zstandard Huffman table")
        return HuffmanTable(accuracyLog, tableSymbols, tableBits) to consumed
    }

    private fun decodeHuffmanStream(table: HuffmanTable, data: ByteArray, start: Int, length: Int, target: Int, output: ByteArray, outputOffset: Int) {
        if (length <= 0) {
            if (target == 0) return
            throw CompressionException.TruncatedInput("Missing Zstandard Huffman stream", start)
        }

        val reader = ReverseBitReader(data, start, length)
        var written = 0

        while (written < target) {
            val index = reader.peekBits(table.accuracyLog)
            output[outputOffset + written] = table.symbols[index].toByte()
            val bits = table.numBits[index]
            reader.skipBits(bits)
            written++
        }

        if (reader.remainingBits != 0) throw CompressionException.InvalidData("Trailing bits in Zstandard Huffman stream", start)
    }

    private fun readLiterals(data: ByteArray, start: Int, end: Int, frame: FrameState): Pair<ByteArray, Int> {
        if (start >= end) throw CompressionException.TruncatedInput("Missing Zstandard literals section", start)
        val first = data[start].toInt() and 0xFF
        val type = first and 3
        val sizeFormat = (first ushr 2) and 3

        if (type <= 1) {
            var regeneratedSize: Int
            val headerSize: Int
            when (sizeFormat) {
                0, 2 -> {
                    regeneratedSize = first ushr 3
                    headerSize = 1
                }
                1 -> {
                    if (start + 2 > end) throw CompressionException.TruncatedInput("Truncated Zstandard literals header", start)
                    regeneratedSize = (first ushr 4) + ((data[start + 1].toInt() and 0xFF) shl 4)
                    headerSize = 2
                }
                else -> {
                    if (start + 3 > end) throw CompressionException.TruncatedInput("Truncated Zstandard literals header", start)
                    regeneratedSize = (first ushr 4) + ((data[start + 1].toInt() and 0xFF) shl 4) + ((data[start + 2].toInt() and 0xFF) shl 12)
                    headerSize = 3
                }
            }

            if (regeneratedSize > BLOCK_MAX_SIZE) throw CompressionException.InvalidData("Zstandard literals too large", start)

            return if (type == 0) {
                if (start + headerSize + regeneratedSize > end) throw CompressionException.TruncatedInput("Truncated Zstandard raw literals", start)
                val literals = data.copyOfRange(start + headerSize, start + headerSize + regeneratedSize)
                literals to (headerSize + regeneratedSize)
            }
            else {
                if (start + headerSize + 1 > end) throw CompressionException.TruncatedInput("Missing Zstandard RLE literal", start)
                val literals = ByteArray(regeneratedSize) { data[start + headerSize] }
                literals to (headerSize + 1)
            }
        }

        var regeneratedSize: Int
        var compressedSize: Int
        val headerSize: Int
        val singleStream: Boolean

        when (sizeFormat) {
            0, 1 -> {
                if (start + 3 > end) throw CompressionException.TruncatedInput("Truncated Zstandard literals header", start)
                val value = (first ushr 4) or ((data[start + 1].toInt() and 0xFF) shl 4) or ((data[start + 2].toInt() and 0xFF) shl 12)
                regeneratedSize = value and 0x3FF
                compressedSize = (value ushr 10) and 0x3FF
                headerSize = 3
                singleStream = sizeFormat == 0
            }
            2 -> {
                if (start + 4 > end) throw CompressionException.TruncatedInput("Truncated Zstandard literals header", start)
                var value = 0
                for (index in 0 ..< 4) value = value or ((data[start + index].toInt() and 0xFF) shl (index * 8))
                value = value ushr 4
                regeneratedSize = value and 0x3FFF
                compressedSize = (value ushr 14) and 0x3FFF
                headerSize = 4
                singleStream = false
            }
            else -> {
                if (start + 5 > end) throw CompressionException.TruncatedInput("Truncated Zstandard literals header", start)
                var value = 0L
                for (index in 0 ..< 5) value = value or ((data[start + index].toLong() and 0xFF) shl (index * 8))
                regeneratedSize = (value ushr 4).toInt() and 0x3FFFF
                compressedSize = (value ushr 22).toInt() and 0x3FFFF
                headerSize = 5
                singleStream = false
            }
        }

        if (regeneratedSize > BLOCK_MAX_SIZE) throw CompressionException.InvalidData("Zstandard literals too large", start)
        if (compressedSize <= 0 || start + headerSize + compressedSize > end) throw CompressionException.TruncatedInput("Truncated Zstandard compressed literals", start)
        val sectionStart = start + headerSize
        val sectionEnd = sectionStart + compressedSize
        var streamsStart = sectionStart
        val table: HuffmanTable

        if (type == 2) {
            val [parsedTable, treeBytes] = buildHuffmanTable(data, sectionStart, sectionEnd)
            table = parsedTable
            frame.huffmanTable = table
            streamsStart += treeBytes
        }
        else {
            table = frame.huffmanTable ?: throw CompressionException.InvalidData("Zstandard treeless literals without Huffman tree", start)
        }

        val literals = ByteArray(regeneratedSize)
        val streamsSize = sectionEnd - streamsStart

        if (singleStream) {
            decodeHuffmanStream(table, data, streamsStart, streamsSize, regeneratedSize, literals, 0)
        }
        else {
            if (streamsSize < 10) throw CompressionException.InvalidData("Zstandard 4-stream literals section too small", streamsStart)

            val stream1 = (data[streamsStart].toInt() and 0xFF) or ((data[streamsStart + 1].toInt() and 0xFF) shl 8)
            val stream2 = (data[streamsStart + 2].toInt() and 0xFF) or ((data[streamsStart + 3].toInt() and 0xFF) shl 8)
            val stream3 = (data[streamsStart + 4].toInt() and 0xFF) or ((data[streamsStart + 5].toInt() and 0xFF) shl 8)
            val contentStart = streamsStart + 6
            val stream4 = streamsSize - 6 - stream1 - stream2 - stream3

            if (stream1 <= 0 || stream2 <= 0 || stream3 <= 0 || stream4 <= 0) throw CompressionException.InvalidData("Invalid Zstandard Huffman stream sizes", streamsStart)

            val segmentSize = (regeneratedSize + 3) / 4
            val lastSize = regeneratedSize - segmentSize * 3

            if (lastSize < 0) throw CompressionException.InvalidData("Invalid Zstandard Huffman regenerated size", start)

            var cursor = contentStart
            decodeHuffmanStream(table, data, cursor, stream1, segmentSize, literals, 0)
            cursor += stream1
            decodeHuffmanStream(table, data, cursor, stream2, segmentSize, literals, segmentSize)
            cursor += stream2
            decodeHuffmanStream(table, data, cursor, stream3, segmentSize, literals, segmentSize * 2)
            cursor += stream3
            decodeHuffmanStream(table, data, cursor, stream4, lastSize, literals, segmentSize * 3)
        }

        return literals to (headerSize + compressedSize)
    }

    private fun buildSequenceTable(
        mode: Int,
        factor: Int,
        maxSymbol: Int,
        maxAccuracyLog: Int,
        data: ByteArray,
        start: Int,
        end: Int,
        previous: FseTable?,
    ): Pair<FseTable, Int> = when (mode) {
        0 -> when (factor) {
            0 -> llPredefined to 0
            1 -> ofPredefined to 0
            else -> mlPredefined to 0
        }
        1 -> {
            if (start >= end) throw CompressionException.TruncatedInput("Missing Zstandard RLE table symbol", start)
            val symbol = data[start].toInt() and 0xFF
            if (symbol > maxSymbol) throw CompressionException.InvalidData("Invalid Zstandard RLE table symbol", start)
            FseTable.rle(symbol) to 1
        }
        2 -> {
            val parsed = readFseNCount(data, start, end, maxSymbol, maxAccuracyLog)
            var nonzero = 0
            for (index in 0 .. parsed.maxSymbol) if (parsed.counts[index] != 0) nonzero++
            if (nonzero < 2) throw CompressionException.InvalidData("Zstandard FSE table needs multiple symbols", start)
            buildFseTable(parsed.counts, parsed.accuracyLog, parsed.maxSymbol) to parsed.bytesConsumed
        }
        3 -> (previous ?: throw CompressionException.InvalidData("Zstandard repeat table without previous table", start)) to 0
        else -> throw CompressionException.InvalidData("Invalid Zstandard sequence table mode", start)
    }

    private fun decodeCompressedBlock(
        data: ByteArray,
        start: Int,
        end: Int,
        output: CompressionOutput,
        frameStart: Int,
        windowSize: Long,
        frame: FrameState,
    ) {
        val blockOutputStart = output.position
        val [literals, literalsConsumed] = readLiterals(data, start, end, frame)
        var position = start + literalsConsumed
        if (position >= end) throw CompressionException.TruncatedInput("Missing Zstandard sequences section", position)
        var sequenceCount = data[position++].toInt() and 0xFF

        if (sequenceCount > 0x7F) {
            if (sequenceCount == 0xFF) {
                if (position + 2 > end) throw CompressionException.TruncatedInput("Truncated Zstandard sequence count", position)
                sequenceCount = (data[position].toInt() and 0xFF) + ((data[position + 1].toInt() and 0xFF) shl 8) + 0x7F00
                position += 2
            }
            else {
                if (position >= end) throw CompressionException.TruncatedInput("Truncated Zstandard sequence count", position)
                sequenceCount = ((sequenceCount - 0x80) shl 8) + (data[position++].toInt() and 0xFF)
            }
        }

        if (sequenceCount == 0) {
            if (position != end) throw CompressionException.InvalidData("Extraneous data in Zstandard sequences section", position)
            if (literals.size > BLOCK_MAX_SIZE) throw CompressionException.InvalidData("Zstandard block too large")
            output.write(literals, 0, literals.size)
            return
        }

        if (position >= end) throw CompressionException.TruncatedInput("Missing Zstandard sequence modes", position)
        val modes = data[position++].toInt() and 0xFF
        if (modes and 3 != 0) throw CompressionException.InvalidData("Reserved Zstandard sequence mode bits are set", position - 1)
        val llMode = (modes ushr 6) and 3
        val ofMode = (modes ushr 4) and 3
        val mlMode = (modes ushr 2) and 3

        val [llTable, llBytes] = buildSequenceTable(llMode, 0, 35, 9, data, position, end, frame.llTable)
        position += llBytes
        val [ofTable, ofBytes] = buildSequenceTable(ofMode, 1, 31, 8, data, position, end, frame.ofTable)
        position += ofBytes
        val [mlTable, mlBytes] = buildSequenceTable(mlMode, 2, 52, 9, data, position, end, frame.mlTable)
        position += mlBytes
        frame.llTable = llTable
        frame.ofTable = ofTable
        frame.mlTable = mlTable

        val bitstreamLength = end - position
        if (bitstreamLength <= 0) throw CompressionException.TruncatedInput("Missing Zstandard sequences bitstream", position)
        val bits = ReverseBitReader(data, position, bitstreamLength)
        var stateLL = bits.readBits(llTable.accuracyLog)
        var stateOF = bits.readBits(ofTable.accuracyLog)
        var stateML = bits.readBits(mlTable.accuracyLog)
        var literalPosition = 0
        val frameHistoryStart = frameStart - output.start

        repeat(sequenceCount) { sequenceIndex ->
            val llCode = llTable.symbol[stateLL]
            val ofCode = ofTable.symbol[stateOF]
            val mlCode = mlTable.symbol[stateML]
            val llBitsCount = LL_BITS[llCode]
            val mlBitsCount = ML_BITS[mlCode]
            val ll0 = LL_BASE[llCode] == 0
            var offset: Long

            if (ofCode > 1) {
                val ofBase = if (ofCode <= 1) ofCode.toLong() else (1L shl ofCode) - 3L
                offset = ofBase + bits.readBits(ofCode).toLong()
                frame.rep[2] = frame.rep[1]
                frame.rep[1] = frame.rep[0]
                frame.rep[0] = offset.toInt()
            }
            else if (ofCode == 0) {
                val index = if (ll0) 1 else 0
                offset = frame.rep[index].toLong()
                frame.rep[1] = frame.rep[if (ll0) 0 else 1]
                frame.rep[0] = offset.toInt()
            }
            else {
                val code = 1 + (if (ll0) 1 else 0) + bits.readBits(1)
                var temp = if (code == 3) frame.rep[0] - 1 else frame.rep[code]
                if (temp == 0) temp = -1
                if (code != 1) frame.rep[2] = frame.rep[1]
                frame.rep[1] = frame.rep[0]
                frame.rep[0] = temp
                offset = temp.toLong()
            }

            val matchLength = ML_BASE[mlCode] + if (mlBitsCount > 0) bits.readBits(mlBitsCount) else 0
            val literalLength = LL_BASE[llCode] + if (llBitsCount > 0) bits.readBits(llBitsCount) else 0

            if (sequenceIndex + 1 < sequenceCount) {
                stateLL = llTable.baseline[stateLL] + bits.readBits(llTable.numBits[stateLL])
                stateML = mlTable.baseline[stateML] + bits.readBits(mlTable.numBits[stateML])
                stateOF = ofTable.baseline[stateOF] + bits.readBits(ofTable.numBits[stateOF])
            }

            if (literalPosition + literalLength > literals.size) throw CompressionException.InvalidData("Zstandard sequence literals exceed literal buffer")

            if (literalLength > 0) {
                output.write(literals, literalPosition, literalLength)
                literalPosition += literalLength
            }

            if (offset !in 1 .. windowSize) throw CompressionException.InvalidData("Invalid Zstandard match offset")
            val producedInFrame = output.position - frameStart
            if (offset > producedInFrame) throw CompressionException.InvalidData("Zstandard match offset exceeds decoded history")
            output.copyMatch(offset.toInt(), matchLength, frameHistoryStart)
        }

        if (bits.remainingBits != 0) throw CompressionException.InvalidData("Trailing bits in Zstandard sequences bitstream", position)
        if (literalPosition < literals.size) output.write(literals, literalPosition, literals.size - literalPosition)
        val blockUncompressed = output.position - blockOutputStart
        val maximumBlock = minOf(windowSize, BLOCK_MAX_SIZE.toLong())
        if (blockUncompressed > maximumBlock) throw CompressionException.InvalidData("Zstandard block exceeds maximum size", start)
    }

    private fun decodePlatformFrame(data: ByteArray, start: Int, block: Int, end: Int, size: Long, output: CompressionOutput): Int? {
        if (size !in 256L .. output.remainingCapacity.toLong() || end - block < 3) return null
        val blockHeader = (data[block].toInt() and 0xFF) or ((data[block + 1].toInt() and 0xFF) shl 8) or ((data[block + 2].toInt() and 0xFF) shl 16)
        if ((blockHeader ushr 1) and 3 != 2) return null
        // Compact single blocks with a few long matches are cheap in the common decoder.
        if (blockHeader and 1 != 0 && blockHeader ushr 3 < 512) return null
        val backend = platformCompression(PlatformCompressionFormat.Zstandard) ?: return null
        val consumed = output.decodePlatform(backend, data, start, end, size.toInt()) ?: return null
        return start + consumed
    }

    private fun decodeFrame(data: ByteArray, start: Int, end: Int, output: CompressionOutput): Int {
        var position = start

        fun readByte(): Int {
            if (position >= end) throw CompressionException.TruncatedInput("Truncated Zstandard frame", position)
            return data[position++].toInt() and 0xFF
        }

        fun readLE(count: Int): Long {
            var value = 0L
            for (index in 0 ..< count) value = value or (readByte().toLong() shl (index * 8))
            return value
        }

        val frameStart = output.position
        val descriptor = readByte()
        val fcsFlag = descriptor ushr 6
        val singleSegment = descriptor and 0x20 != 0
        if (descriptor and 0x08 != 0) throw CompressionException.InvalidData("Zstandard reserved frame header bit is set", position - 1)
        val hasChecksum = descriptor and 0x04 != 0
        val dictFlag = descriptor and 3
        var windowSize: Long

        if (singleSegment) windowSize = 0 else {
            val windowDescriptor = readByte()
            val exponent = windowDescriptor ushr 3
            val mantissa = windowDescriptor and 7
            val windowBase = 1L shl (10 + exponent)
            windowSize = windowBase + (windowBase ushr 3) * mantissa
        }

        val dictSize = when (dictFlag) {
            0 -> 0
            1 -> 1
            2 -> 2
            else -> 4
        }

        if (dictSize > 0) {
            val dictionary = readLE(dictSize)
            if (dictionary != 0L) throw CompressionException.UnsupportedFormat("Zstandard dictionaries are not supported", position - dictSize)
        }

        val fcsSize = when (fcsFlag) {
            0 -> if (singleSegment) 1 else 0
            1 -> 2
            2 -> 4
            else -> 8
        }

        var frameContentSize = -1L

        if (fcsSize > 0) {
            val value = readLE(fcsSize)
            if (fcsSize == 8 && (value == -2L || value == -1L)) throw CompressionException.InvalidData("Invalid Zstandard frame content size", position - 8)
            frameContentSize = if (fcsSize == 2) value + 256 else value
            if (singleSegment) windowSize = frameContentSize
        }

        if (windowSize < 0 || windowSize > Int.MAX_VALUE.toLong() || (windowSize == 0L && frameContentSize != 0L)) throw CompressionException.UnsupportedFormat("Unsupported Zstandard window size", position)

        val platformEnd = decodePlatformFrame(data, start - 4, position, end, frameContentSize, output)
        if (platformEnd != null) return platformEnd

        val frame = FrameState()
        var lastBlock = false

        while (!lastBlock) {
            if (position + 3 > end) throw CompressionException.TruncatedInput("Truncated Zstandard block header", position)
            val headerValue = (data[position].toInt() and 0xFF) or ((data[position + 1].toInt() and 0xFF) shl 8) or ((data[position + 2].toInt() and 0xFF) shl 16)
            position += 3
            lastBlock = headerValue and 1 != 0

            val blockType = (headerValue ushr 1) and 3
            val blockSize = headerValue ushr 3
            if (blockType == 3) throw CompressionException.InvalidData("Reserved Zstandard block type", position - 3)
            if (blockSize > BLOCK_MAX_SIZE) throw CompressionException.InvalidData("Zstandard block size too large", position - 3)

            when (blockType) {
                0 -> {
                    if (position + blockSize > end) throw CompressionException.TruncatedInput("Truncated Zstandard raw block", position)
                    if (blockSize > minOf(windowSize, BLOCK_MAX_SIZE.toLong())) throw CompressionException.InvalidData("Zstandard raw block exceeds maximum size", position)
                    output.write(data, position, blockSize)
                    position += blockSize
                }
                1 -> {
                    val value = readByte()
                    if (blockSize > minOf(windowSize, BLOCK_MAX_SIZE.toLong())) throw CompressionException.InvalidData("Zstandard RLE block exceeds maximum size", position - 1)
                    output.fill(value, blockSize)
                }
                else -> {
                    if (position + blockSize > end) throw CompressionException.TruncatedInput("Truncated Zstandard compressed block", position)
                    decodeCompressedBlock(data, position, position + blockSize, output, frameStart, windowSize, frame)
                    position += blockSize
                }
            }
        }

        val frameSize = output.position - frameStart

        if (frameContentSize >= 0 && frameSize.toLong() != frameContentSize) throw CompressionException.InvalidData("Zstandard frame content size mismatch", position)

        if (hasChecksum) {
            val expected = readLE(4).toInt()
            val actual = XXHash64.newDigest().use {
                it.update(output.bytes, frameStart, output.position)
                it.finish()
            }.toInt()
            if (expected != actual) throw CompressionException.ChecksumMismatch("Zstandard content checksum mismatch", position - 4)
        }

        return position
    }

    fun decode(data: ByteArray, output: CompressionOutput) {
        var position = 0
        val end = data.size

        while (position < end) {
            if (position + 4 > end) throw CompressionException.TruncatedInput("Truncated Zstandard frame magic", position)
            val magic = (data[position].toInt() and 0xFF) or ((data[position + 1].toInt() and 0xFF) shl 8) or ((data[position + 2].toInt() and 0xFF) shl 16) or ((data[position + 3].toInt() and 0xFF) shl 24)

            if (magic == MAGIC) {
                position = decodeFrame(data, position + 4, end, output)
            }
            else if (magic and MAGIC_SKIPPABLE_MASK == MAGIC_SKIPPABLE) {
                if (position + 8 > end) throw CompressionException.TruncatedInput("Truncated Zstandard skippable frame", position)
                val size = ((data[position + 4].toLong() and 0xFF) or ((data[position + 5].toLong() and 0xFF) shl 8) or ((data[position + 6].toLong() and 0xFF) shl 16) or ((data[position + 7].toLong() and 0xFF) shl 24))
                if (size > end - position - 8) throw CompressionException.TruncatedInput("Truncated Zstandard skippable frame", position)
                position += 8 + size.toInt()
            }
            else throw CompressionException.InvalidData("Invalid Zstandard frame magic", position)
        }
        if (data.isEmpty()) throw CompressionException.TruncatedInput("Empty Zstandard stream", 0)
    }
}
