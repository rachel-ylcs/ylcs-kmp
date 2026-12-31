package love.yinlin.foundation.compression.brotli

import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionOutput

/**
 * Brotli RFC 7932 解码器实现。
 *
 * 采用整段输入输出接口，读取历史数据和静态字典后直接写入目标输出。
 */
internal object BrotliDecoder {
    private const val DEFAULT_CODE_LENGTH = 8
    private const val CODE_LENGTH_REPEAT_CODE = 16
    private const val NUM_LITERAL_CODES = 256
    private const val NUM_INSERT_AND_COPY_CODES = 704
    private const val NUM_BLOCK_LENGTH_CODES = 26
    private const val LITERAL_CONTEXT_BITS = 6
    private const val DISTANCE_CONTEXT_BITS = 2
    private const val HUFFMAN_TABLE_BITS = 8
    private const val HUFFMAN_TABLE_MASK = 0xFF
    private const val CODE_LENGTH_CODES = 18
    private const val HUFFMAN_MAX_TABLE_SIZE = 1080
    private const val MAX_HUFFMAN_LENGTH = 15
    private const val NUM_DISTANCE_SHORT_CODES = 16

    private val CODE_LENGTH_CODE_ORDER = [1, 2, 3, 4, 0, 5, 17, 6, 16, 7, 8, 9, 10, 11, 12, 13, 14, 15]
    private val DISTANCE_SHORT_CODE_INDEX_OFFSET = [3, 2, 1, 0, 3, 3, 3, 3, 3, 3, 2, 2, 2, 2, 2, 2]
    private val DISTANCE_SHORT_CODE_VALUE_OFFSET = [0, 0, 0, 0, -1, 1, -2, 2, -3, 3, -1, 1, -2, 2, -3, 3]
    private val FIXED_TABLE = [
        0x020000, 0x020004, 0x020003, 0x030002, 0x020000, 0x020004, 0x020003, 0x040001,
        0x020000, 0x020004, 0x020003, 0x030002, 0x020000, 0x020004, 0x020003, 0x040005,
    ]
    private val DICTIONARY_OFFSETS_BY_LENGTH = [
        0, 0, 0, 0, 0, 4096, 9216, 21504, 35840, 44032, 53248, 63488, 74752, 87040, 93696, 100864,
        104704, 106752, 108928, 113536, 115968, 118528, 119872, 121280, 122016,
    ]
    private val DICTIONARY_SIZE_BITS_BY_LENGTH = [
        0, 0, 0, 0, 10, 10, 11, 11, 10, 10, 10, 10, 10, 9, 9, 8, 7, 7, 8, 7, 7, 6, 6, 5, 5,
    ]

    private class BitReader(val data: ByteArray) {
        private val totalBits = data.size * 8
        var bitPosition = 0

        fun readBits(count: Int): Int {
            if (count == 0) return 0
            if (bitPosition + count > totalBits) throw CompressionException.TruncatedInput("Truncated Brotli stream", data.size)
            var result = 0
            var shift = 0
            var remaining = count
            var position = bitPosition

            while (remaining > 0) {
                val byteIndex = position ushr 3
                val offset = position and 7
                val take = minOf(remaining, 8 - offset)
                val bits = ((data[byteIndex].toInt() and 0xFF) ushr offset) and ((1 shl take) - 1)
                result = result or (bits shl shift)
                position += take
                shift += take
                remaining -= take
            }

            bitPosition = position
            return result
        }

        fun peekBits(count: Int): Int {
            var result = 0
            var shift = 0
            var remaining = count
            var position = bitPosition

            while (remaining > 0) {
                val byteIndex = position ushr 3
                val offset = position and 7
                val take = minOf(remaining, 8 - offset)
                val bits = if (byteIndex < data.size) {
                    ((data[byteIndex].toInt() and 0xFF) ushr offset) and ((1 shl take) - 1)
                }
                else 0
                result = result or (bits shl shift)
                position += take
                shift += take
                remaining -= take
            }

            return result
        }

        fun skipBits(count: Int) {
            if (bitPosition + count > totalBits) throw CompressionException.TruncatedInput("Truncated Brotli stream", data.size)
            bitPosition += count
        }

        fun jumpToByteBoundary() {
            val padding = (8 - (bitPosition and 7)) and 7
            if (padding != 0 && readBits(padding) != 0) throw CompressionException.InvalidData("Corrupted Brotli padding bits", bitPosition / 8)
        }

        fun copyRaw(output: CompressionOutput, count: Int) {
            if ((bitPosition and 7) != 0) throw CompressionException.InvalidData("Unaligned Brotli raw data")
            val start = bitPosition ushr 3
            if (start + count > data.size) throw CompressionException.TruncatedInput("Truncated Brotli raw block", data.size)
            output.write(data, start, count)
            bitPosition += count * 8
        }

        fun checkEnd() {
            if (bitPosition != totalBits) throw CompressionException.InvalidData("Trailing data after Brotli stream", bitPosition / 8)
        }
    }

    private class HuffmanTreeGroup {
        var alphabetSize = 0
        var codes: IntArray = []
        var trees: IntArray = []

        fun init(alphabetSize: Int, treeCount: Int) {
            this.alphabetSize = alphabetSize
            codes = IntArray(treeCount * HUFFMAN_MAX_TABLE_SIZE)
            trees = IntArray(treeCount)
        }

        fun decode(br: BitReader) {
            var next = 0

            for (index in trees.indices) {
                trees[index] = next
                readHuffmanCode(alphabetSize, codes, next, br)
                next += HUFFMAN_MAX_TABLE_SIZE
            }
        }
    }

    private fun getNextKey(key: Int, length: Int): Int {
        var step = 1 shl (length - 1)
        while (key and step != 0) step = step ushr 1
        return (key and (step - 1)) + step
    }

    private fun replicateValue(table: IntArray, offset: Int, step: Int, end: Int, item: Int) {
        var cursor = end
        do {
            cursor -= step
            table[offset + cursor] = item
        } while (cursor > 0)
    }

    private fun nextTableBitSize(count: IntArray, length: Int, rootBits: Int): Int {
        var left = 1 shl (length - rootBits)
        var current = length

        while (current < MAX_HUFFMAN_LENGTH) {
            left -= count[current]
            if (left <= 0) break
            current++
            left = left shl 1
        }

        return current - rootBits
    }

    private fun buildHuffmanTable(rootTable: IntArray, tableOffset: Int, rootBits: Int, codeLengths: IntArray, codeLengthsSize: Int) {
        val sorted = IntArray(codeLengthsSize)
        val count = IntArray(MAX_HUFFMAN_LENGTH + 1)
        val offset = IntArray(MAX_HUFFMAN_LENGTH + 1)

        for (symbol in 0 ..< codeLengthsSize) {
            count[codeLengths[symbol]]++
        }

        offset[1] = 0

        for (length in 1 ..< MAX_HUFFMAN_LENGTH) {
            offset[length + 1] = offset[length] + count[length]
        }

        for (symbol in 0 ..< codeLengthsSize) {
            val length = codeLengths[symbol]
            if (length != 0) sorted[offset[length]++] = symbol
        }

        var tableBits = rootBits
        var tableSize = 1 shl tableBits
        var totalSize = tableSize

        if (offset[MAX_HUFFMAN_LENGTH] == 1) {
            for (key in 0 ..< totalSize) rootTable[tableOffset + key] = sorted[0]
            return
        }

        var key = 0
        var symbol = 0
        var length = 1
        var step = 2

        while (length <= rootBits) {
            while (count[length] > 0) {
                replicateValue(rootTable, tableOffset + key, step, tableSize, (length shl 16) or sorted[symbol++])
                key = getNextKey(key, length)
                count[length]--
            }
            length++
            step = step shl 1
        }

        val mask = totalSize - 1
        var low = -1
        var currentOffset = tableOffset
        length = rootBits + 1
        step = 2

        while (length <= MAX_HUFFMAN_LENGTH) {
            while (count[length] > 0) {
                if (key and mask != low) {
                    currentOffset += tableSize
                    tableBits = nextTableBitSize(count, length, rootBits)
                    tableSize = 1 shl tableBits
                    totalSize += tableSize
                    low = key and mask
                    rootTable[tableOffset + low] = ((tableBits + rootBits) shl 16) or (currentOffset - tableOffset - low)
                }
                replicateValue(rootTable, currentOffset + (key shr rootBits), step, tableSize, ((length - rootBits) shl 16) or sorted[symbol++])
                key = getNextKey(key, length)
                count[length]--
            }
            length++
            step = step shl 1
        }
    }

    private fun readSymbol(table: IntArray, offset: Int, br: BitReader): Int {
        val value = br.peekBits(MAX_HUFFMAN_LENGTH)
        var index = offset + (value and HUFFMAN_TABLE_MASK)
        val first = table[index]
        val bits = first ushr 16
        val symbol = first and 0xFFFF

        if (bits <= HUFFMAN_TABLE_BITS) {
            br.skipBits(bits)
            return symbol
        }

        index += symbol
        val mask = (1 shl bits) - 1
        index += (value and mask) ushr HUFFMAN_TABLE_BITS
        br.skipBits((table[index] ushr 16) + HUFFMAN_TABLE_BITS)
        return table[index] and 0xFFFF
    }

    private fun decodeVarLenUnsignedByte(br: BitReader): Int {
        if (br.readBits(1) != 0) {
            val n = br.readBits(3)
            if (n == 0) return 1
            return br.readBits(n) + (1 shl n)
        }
        return 0
    }

    private fun readHuffmanCodeLengths(codeLengthCodeLengths: IntArray, numSymbols: Int, codeLengths: IntArray, br: BitReader) {
        var symbol = 0
        var prevCodeLen = DEFAULT_CODE_LENGTH
        var repeatCount = 0
        var repeatCodeLen = 0
        var space = 32768
        val table = IntArray(HUFFMAN_MAX_TABLE_SIZE)
        buildHuffmanTable(table, 0, 5, codeLengthCodeLengths, CODE_LENGTH_CODES)

        while (symbol < numSymbols && space > 0) {
            val p = br.peekBits(5)
            val entry = table[p]
            br.skipBits(entry ushr 16)
            val codeLen = entry and 0xFFFF

            if (codeLen < CODE_LENGTH_REPEAT_CODE) {
                repeatCount = 0
                codeLengths[symbol++] = codeLen
                if (codeLen != 0) {
                    prevCodeLen = codeLen
                    space -= 32768 shr codeLen
                }
            }
            else {
                val extraBits = codeLen - 14
                var newLen = 0
                if (codeLen == CODE_LENGTH_REPEAT_CODE) newLen = prevCodeLen

                if (repeatCodeLen != newLen) {
                    repeatCount = 0
                    repeatCodeLen = newLen
                }

                val oldRepeat = repeatCount

                if (repeatCount > 0) {
                    repeatCount -= 2
                    repeatCount = repeatCount shl extraBits
                }

                repeatCount += br.readBits(extraBits) + 3
                val repeatDelta = repeatCount - oldRepeat
                if (symbol + repeatDelta > numSymbols) throw CompressionException.InvalidData("Brotli symbol repeat exceeds alphabet")
                repeat(repeatDelta) { codeLengths[symbol++] = repeatCodeLen }
                if (repeatCodeLen != 0) space -= repeatDelta shl (15 - repeatCodeLen)
            }
        }

        if (space != 0) throw CompressionException.InvalidData("Brotli Huffman code lengths do not fill space")
        for (index in symbol ..< numSymbols) {
            codeLengths[index] = 0
        }
    }

    private fun readHuffmanCode(alphabetSize: Int, table: IntArray, offset: Int, br: BitReader) {
        var ok = true
        val codeLengths = IntArray(alphabetSize)
        val simpleCodeOrSkip = br.readBits(2)

        if (simpleCodeOrSkip == 1) {
            var maxBitsCounter = alphabetSize - 1
            var maxBits = 0
            val symbols = IntArray(4)
            val numSymbols = br.readBits(2) + 1

            while (maxBitsCounter != 0) {
                maxBitsCounter = maxBitsCounter ushr 1
                maxBits++
            }

            for (index in 0 ..< numSymbols) {
                symbols[index] = br.readBits(maxBits) % alphabetSize
                codeLengths[symbols[index]] = 2
            }

            codeLengths[symbols[0]] = 1

            when (numSymbols) {
                1 -> {}
                2 -> {
                    ok = symbols[0] != symbols[1]
                    codeLengths[symbols[1]] = 1
                }
                3 -> ok = symbols[0] != symbols[1] && symbols[0] != symbols[2] && symbols[1] != symbols[2]
                else -> {
                    ok = symbols[0] != symbols[1] && symbols[0] != symbols[2] && symbols[0] != symbols[3] &&
                        symbols[1] != symbols[2] && symbols[1] != symbols[3] && symbols[2] != symbols[3]
                    if (br.readBits(1) == 1) {
                        codeLengths[symbols[2]] = 3
                        codeLengths[symbols[3]] = 3
                    }
                    else codeLengths[symbols[0]] = 2
                }
            }
        }
        else {
            val codeLengthCodeLengths = IntArray(CODE_LENGTH_CODES)
            var space = 32
            var numCodes = 0
            var index = simpleCodeOrSkip

            while (index < CODE_LENGTH_CODES && space > 0) {
                val codeLenIdx = CODE_LENGTH_CODE_ORDER[index]
                val p = br.peekBits(4)
                val entry = FIXED_TABLE[p]
                br.skipBits(entry ushr 16)
                val value = entry and 0xFFFF
                codeLengthCodeLengths[codeLenIdx] = value
                if (value != 0) {
                    space -= 32 shr value
                    numCodes++
                }
                index++
            }

            ok = numCodes == 1 || space == 0
            if (!ok) throw CompressionException.InvalidData("Invalid Brotli code length code")
            readHuffmanCodeLengths(codeLengthCodeLengths, alphabetSize, codeLengths, br)
        }

        if (!ok) throw CompressionException.InvalidData("Invalid Brotli Huffman code")
        buildHuffmanTable(table, offset, HUFFMAN_TABLE_BITS, codeLengths, alphabetSize)
    }

    private fun moveToFront(values: IntArray, index: Int) {
        val value = values[index]
        var cursor = index
        while (cursor > 0) {
            values[cursor] = values[cursor - 1]
            cursor--
        }
        values[0] = value
    }

    private fun inverseMoveToFrontTransform(bytes: ByteArray, length: Int) {
        val transform = IntArray(256) { it }

        for (index in 0 ..< length) {
            val mtfIndex = bytes[index].toInt() and 0xFF
            bytes[index] = transform[mtfIndex].toByte()
            if (mtfIndex != 0) moveToFront(transform, mtfIndex)
        }
    }

    private fun decodeContextMap(contextMapSize: Int, contextMap: ByteArray, br: BitReader): Int {
        val numTrees = decodeVarLenUnsignedByte(br) + 1

        if (numTrees == 1) {
            contextMap.fill(0, 0, contextMapSize)
            return numTrees
        }

        val useRleForZeros = br.readBits(1) == 1
        var maxRunLengthPrefix = 0
        if (useRleForZeros) maxRunLengthPrefix = br.readBits(4) + 1
        val table = IntArray(HUFFMAN_MAX_TABLE_SIZE)
        readHuffmanCode(numTrees + maxRunLengthPrefix, table, 0, br)
        var index = 0

        while (index < contextMapSize) {
            val code = readSymbol(table, 0, br)
            if (code == 0) {
                contextMap[index++] = 0
            }
            else if (code <= maxRunLengthPrefix) {
                var repetitions = (1 shl code) + br.readBits(code)
                while (repetitions != 0) {
                    if (index >= contextMapSize) throw CompressionException.InvalidData("Corrupted Brotli context map")
                    contextMap[index++] = 0
                    repetitions--
                }
            }
            else {
                contextMap[index++] = (code - maxRunLengthPrefix).toByte()
            }
        }

        if (br.readBits(1) == 1) inverseMoveToFrontTransform(contextMap, contextMapSize)
        return numTrees
    }

    private fun readBlockLength(table: IntArray, offset: Int, br: BitReader): Int {
        val code = readSymbol(table, offset, br)
        val bits = BrotliData.BLOCK_LENGTH_N_BITS[code]
        return BrotliData.BLOCK_LENGTH_OFFSET[code] + br.readBits(bits)
    }

    private fun translateShortCodes(code: Int, ringBuffer: IntArray, index: Int): Int {
        if (code < NUM_DISTANCE_SHORT_CODES) {
            var position = index + DISTANCE_SHORT_CODE_INDEX_OFFSET[code]
            position = position and 3
            return ringBuffer[position] + DISTANCE_SHORT_CODE_VALUE_OFFSET[code]
        }
        return code - NUM_DISTANCE_SHORT_CODES + 1
    }

    private fun decodeWindowBits(br: BitReader): Int {
        if (br.readBits(1) == 0) return 16
        val n = br.readBits(3)
        if (n != 0) return 17 + n
        val m = br.readBits(3)
        if (m != 0) return 8 + m
        return 17
    }

    private fun writeDictionaryWord(output: CompressionOutput, wordOffset: Int, length: Int, transform: BrotliData.Transform): Int {
        val buffer = ByteArray(5 + 24 + 8)
        var offset = 0

        for (byte in transform.prefix) {
            buffer[offset++] = byte.toByte()
        }

        val omitFirst = minOf(if (transform.type >= 12) transform.type - 12 + 1 else 0, length)
        var wordStart = wordOffset + omitFirst
        var remainingLength = length - omitFirst
        remainingLength -= if (transform.type in 1 .. 9) transform.type else 0

        for (_ in 0 ..< remainingLength) {
            buffer[offset++] = BrotliData.DICTIONARY[wordStart++]
        }

        val type = transform.type
        if (type == 10 || type == 11) {
            var uppercaseOffset = offset - remainingLength
            var uppercaseLength = if (type == 10) 1 else remainingLength

            while (uppercaseLength > 0) {
                val value = buffer[uppercaseOffset].toInt() and 0xFF
                if (value < 0xC0) {
                    if (value >= 'a'.code && value <= 'z'.code) buffer[uppercaseOffset] = (buffer[uppercaseOffset].toInt() xor 32).toByte()
                    uppercaseOffset += 1
                    uppercaseLength -= 1
                }
                else if (value < 0xE0) {
                    buffer[uppercaseOffset + 1] = (buffer[uppercaseOffset + 1].toInt() xor 32).toByte()
                    uppercaseOffset += 2
                    uppercaseLength -= 2
                }
                else {
                    buffer[uppercaseOffset + 2] = (buffer[uppercaseOffset + 2].toInt() xor 5).toByte()
                    uppercaseOffset += 3
                    uppercaseLength -= 3
                }
            }
        }

        for (byte in transform.suffix) {
            buffer[offset++] = byte.toByte()
        }

        output.write(buffer, 0, offset)
        return offset
    }

    private class BlockState(
        val numBlockTypes: IntArray,
        val blockLength: IntArray,
        val blockTypeTrees: IntArray,
        val blockLenTrees: IntArray,
        val blockTypeRb: IntArray,
    )

    private fun decodeBlockTypeAndLength(state: BlockState, treeType: Int, br: BitReader) {
        val offset = treeType * 2
        var blockType = readSymbol(state.blockTypeTrees, treeType * HUFFMAN_MAX_TABLE_SIZE, br)
        state.blockLength[treeType] = readBlockLength(state.blockLenTrees, treeType * HUFFMAN_MAX_TABLE_SIZE, br)

        blockType = when (blockType) {
            1 -> state.blockTypeRb[offset + 1] + 1
            0 -> state.blockTypeRb[offset]
            else -> blockType - 2
        }

        if (blockType >= state.numBlockTypes[treeType]) blockType -= state.numBlockTypes[treeType]
        state.blockTypeRb[offset] = state.blockTypeRb[offset + 1]
        state.blockTypeRb[offset + 1] = blockType
    }

    fun decode(data: ByteArray, output: CompressionOutput) {
        val br = BitReader(data)
        val windowBits = decodeWindowBits(br)
        if (windowBits == 9 || windowBits < 10 || windowBits > 24) throw CompressionException.InvalidData("Invalid Brotli window bits")
        val maxBackwardDistance = (1 shl windowBits) - 16
        val group0 = HuffmanTreeGroup()
        val group1 = HuffmanTreeGroup()
        val group2 = HuffmanTreeGroup()
        val numBlockTypes = IntArray(3)
        val blockLength = IntArray(3)
        val blockTypeTrees = IntArray(3 * HUFFMAN_MAX_TABLE_SIZE)
        val blockLenTrees = IntArray(3 * HUFFMAN_MAX_TABLE_SIZE)
        val blockTypeRb: IntArray = [1, 0, 1, 0, 1, 0]
        val distRb: IntArray = [16, 15, 11, 4]
        var distRbIdx = 0

        while (true) {
            val last = br.readBits(1) == 1
            if (last && br.readBits(1) != 0) break

            val sizeNibbles = br.readBits(2) + 4
            var metaBlockLength = 0
            var isMetadata = false
            var emptyMetadata = false

            if (sizeNibbles == 7) {
                isMetadata = true
                if (br.readBits(1) != 0) throw CompressionException.InvalidData("Corrupted Brotli metadata header")
                val sizeBytes = br.readBits(2)
                if (sizeBytes == 0) {
                    emptyMetadata = true
                }
                else {
                    for (index in 0 ..< sizeBytes) {
                        val bits = br.readBits(8)
                        if (bits == 0 && index + 1 == sizeBytes && sizeBytes > 1) throw CompressionException.InvalidData("Invalid Brotli metadata length")
                        metaBlockLength = metaBlockLength or (bits shl (index * 8))
                    }

                    metaBlockLength += 1
                }
            }
            else {
                for (index in 0 ..< sizeNibbles) {
                    val bits = br.readBits(4)
                    if (bits == 0 && index + 1 == sizeNibbles && sizeNibbles > 4) throw CompressionException.InvalidData("Invalid Brotli meta-block length")
                    metaBlockLength = metaBlockLength or (bits shl (index * 4))
                }

                metaBlockLength += 1
            }

            val isUncompressed = !last && !emptyMetadata && br.readBits(1) == 1

            if (isMetadata) {
                br.jumpToByteBoundary()
                skipBytes(br, metaBlockLength)
                if (last) break
                continue
            }

            if (isUncompressed) {
                br.jumpToByteBoundary()
                br.copyRaw(output, metaBlockLength)
                if (last) break
                continue
            }

            for (type in 0 ..< 3) {
                numBlockTypes[type] = decodeVarLenUnsignedByte(br) + 1
                blockLength[type] = 1 shl 28
                if (numBlockTypes[type] > 1) {
                    readHuffmanCode(numBlockTypes[type] + 2, blockTypeTrees, type * HUFFMAN_MAX_TABLE_SIZE, br)
                    readHuffmanCode(NUM_BLOCK_LENGTH_CODES, blockLenTrees, type * HUFFMAN_MAX_TABLE_SIZE, br)
                    blockLength[type] = readBlockLength(blockLenTrees, type * HUFFMAN_MAX_TABLE_SIZE, br)
                }
            }

            val distancePostfixBits = br.readBits(2)
            val numDirectDistanceCodes = NUM_DISTANCE_SHORT_CODES + (br.readBits(4) shl distancePostfixBits)
            val distancePostfixMask = (1 shl distancePostfixBits) - 1
            val numDistanceCodes = numDirectDistanceCodes + (48 shl distancePostfixBits)
            val contextModes = ByteArray(numBlockTypes[0])
            for (index in 0 ..< numBlockTypes[0]) contextModes[index] = (br.readBits(2) shl 1).toByte()
            val contextMap = ByteArray(numBlockTypes[0] shl LITERAL_CONTEXT_BITS)
            val numLiteralTrees = decodeContextMap(contextMap.size, contextMap, br)
            var trivialLiteralContext = true

            for (index in contextMap.indices) {
                if ((contextMap[index].toInt() and 0xFF) != (index shr LITERAL_CONTEXT_BITS)) {
                    trivialLiteralContext = false
                    break
                }
            }

            val distContextMap = ByteArray(numBlockTypes[2] shl DISTANCE_CONTEXT_BITS)
            val numDistTrees = decodeContextMap(distContextMap.size, distContextMap, br)
            group0.init(NUM_LITERAL_CODES, numLiteralTrees)
            group1.init(NUM_INSERT_AND_COPY_CODES, numBlockTypes[1])
            group2.init(numDistanceCodes, numDistTrees)
            group0.decode(br)
            group1.decode(br)
            group2.decode(br)

            val state = BlockState(numBlockTypes, blockLength, blockTypeTrees, blockLenTrees, blockTypeRb)
            var contextMapSlice = 0
            var distContextMapSlice = 0
            val contextMode = contextModes[0].toInt() and 0xFF
            var contextLookupOffset1 = BrotliData.CONTEXT_LOOKUP_OFFSETS[contextMode]
            var contextLookupOffset2 = BrotliData.CONTEXT_LOOKUP_OFFSETS[contextMode + 1]
            var literalTree = group0.trees[0]
            var treeCommandOffset = group1.trees[0]

            for (index in blockTypeRb.indices) {
                blockTypeRb[index] = if (index % 2 == 0) 1 else 0
            }

            fun switchLiteralBlock() {
                decodeBlockTypeAndLength(state, 0, br)
                val blockType = blockTypeRb[1]
                contextMapSlice = blockType shl LITERAL_CONTEXT_BITS
                literalTree = group0.trees[contextMap[contextMapSlice].toInt() and 0xFF]
                val mode = contextModes[blockType].toInt() and 0xFF
                contextLookupOffset1 = BrotliData.CONTEXT_LOOKUP_OFFSETS[mode]
                contextLookupOffset2 = BrotliData.CONTEXT_LOOKUP_OFFSETS[mode + 1]
            }

            fun switchCommandBlock() {
                decodeBlockTypeAndLength(state, 1, br)
                treeCommandOffset = group1.trees[blockTypeRb[3]]
            }

            fun switchDistanceBlock() {
                decodeBlockTypeAndLength(state, 2, br)
                distContextMapSlice = blockTypeRb[5] shl DISTANCE_CONTEXT_BITS
            }

            while (metaBlockLength > 0) {
                if (blockLength[1] == 0) switchCommandBlock()
                blockLength[1]--
                val command = readSymbol(group1.codes, treeCommandOffset, br)
                var rangeIndex = command ushr 6
                var distanceCode = 0

                if (rangeIndex >= 2) {
                    rangeIndex -= 2
                    distanceCode = -1
                }

                val insertCode = BrotliData.INSERT_RANGE_LUT[rangeIndex] + ((command ushr 3) and 7)
                val copyCode = BrotliData.COPY_RANGE_LUT[rangeIndex] + (command and 7)
                val insertLength = BrotliData.INSERT_LENGTH_OFFSET[insertCode] + br.readBits(BrotliData.INSERT_LENGTH_N_BITS[insertCode])
                val copyLength = BrotliData.COPY_LENGTH_OFFSET[copyCode] + br.readBits(BrotliData.COPY_LENGTH_N_BITS[copyCode])
                if (insertLength > metaBlockLength) throw CompressionException.InvalidData("Brotli insert exceeds meta-block")

                if (trivialLiteralContext) {
                    repeat(insertLength) {
                        if (blockLength[0] == 0) switchLiteralBlock()
                        blockLength[0]--
                        val symbol = readSymbol(group0.codes, literalTree, br)
                        output.writeByte(symbol)
                    }
                }
                else {
                    var prev1 = if (output.size > 0) output.bytes[output.position - 1].toInt() and 0xFF else 0
                    var prev2 = if (output.size > 1) output.bytes[output.position - 2].toInt() and 0xFF else 0

                    repeat(insertLength) {
                        if (blockLength[0] == 0) switchLiteralBlock()
                        val treeIndex = contextMap[contextMapSlice +
                            (BrotliData.CONTEXT_LOOKUP[contextLookupOffset1 + prev1] or BrotliData.CONTEXT_LOOKUP[contextLookupOffset2 + prev2])].toInt() and 0xFF
                        blockLength[0]--
                        prev2 = prev1
                        prev1 = readSymbol(group0.codes, group0.trees[treeIndex], br)
                        output.writeByte(prev1)
                    }
                }

                metaBlockLength -= insertLength
                if (metaBlockLength == 0) break
                if (metaBlockLength < 0) throw CompressionException.InvalidData("Invalid Brotli meta-block length")

                if (distanceCode < 0) {
                    if (blockLength[2] == 0) switchDistanceBlock()
                    blockLength[2]--
                    val context = if (copyLength > 4) 3 else copyLength - 2
                    val treeIndex = distContextMap[distContextMapSlice + context].toInt() and 0xFF
                    distanceCode = readSymbol(group2.codes, group2.trees[treeIndex], br)

                    if (distanceCode >= numDirectDistanceCodes) {
                        distanceCode -= numDirectDistanceCodes
                        val postfix = distanceCode and distancePostfixMask
                        distanceCode = distanceCode ushr distancePostfixBits
                        val n = (distanceCode ushr 1) + 1
                        val offset = ((2 + (distanceCode and 1)) shl n) - 4
                        distanceCode = numDirectDistanceCodes + postfix + ((offset + br.readBits(n)) shl distancePostfixBits)
                    }
                }

                val distance = translateShortCodes(distanceCode, distRb, distRbIdx)
                if (distance < 0) throw CompressionException.InvalidData("Negative Brotli distance")
                val maxDistance = minOf(output.size, maxBackwardDistance)

                if (distance > maxDistance) {
                    if (copyLength !in 4 .. 24) throw CompressionException.InvalidData("Invalid Brotli dictionary reference")
                    val offset = DICTIONARY_OFFSETS_BY_LENGTH[copyLength]
                    val wordId = distance - maxDistance - 1
                    val shift = DICTIONARY_SIZE_BITS_BY_LENGTH[copyLength]
                    val mask = (1 shl shift) - 1
                    val wordIndex = wordId and mask
                    val transformIndex = wordId ushr shift

                    if (transformIndex >= BrotliData.TRANSFORMS.size) throw CompressionException.InvalidData("Invalid Brotli dictionary transform")
                    val wordOffset = offset + wordIndex * copyLength
                    if (wordOffset < 0 || wordOffset + copyLength > BrotliData.DICTIONARY.size) throw CompressionException.InvalidData("Invalid Brotli dictionary word")
                    val length = writeDictionaryWord(output, wordOffset, copyLength, BrotliData.TRANSFORMS[transformIndex])
                    if (length > metaBlockLength) throw CompressionException.InvalidData("Brotli dictionary word exceeds meta-block")

                    metaBlockLength -= length
                }
                else {
                    if (distanceCode > 0) {
                        distRb[distRbIdx and 3] = distance
                        distRbIdx++
                    }

                    if (copyLength > metaBlockLength) throw CompressionException.InvalidData("Brotli copy exceeds meta-block")
                    output.copyMatch(distance, copyLength)
                    metaBlockLength -= copyLength
                }
            }

            if (last) break
        }

        br.jumpToByteBoundary()
        br.checkEnd()
    }

    private fun skipBytes(br: BitReader, count: Int) {
        if ((br.bitPosition and 7) != 0) throw CompressionException.InvalidData("Unaligned Brotli metadata")
        val start = br.bitPosition ushr 3
        if (start + count > br.data.size) throw CompressionException.TruncatedInput("Truncated Brotli metadata", br.data.size)
        br.bitPosition += count * 8
    }
}
