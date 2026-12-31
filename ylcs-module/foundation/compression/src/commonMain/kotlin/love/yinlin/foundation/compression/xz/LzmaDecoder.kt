package love.yinlin.foundation.compression.xz

import love.yinlin.foundation.compression.CompressionException
import love.yinlin.foundation.compression.CompressionOutput

/**
 * LZMA 范围解码与符号模型，供 XZ/LZMA2 单块解码复用
 *
 * 历史数据直接写入 [CompressionOutput]，不单独分配字典缓冲区
 */
internal class LzmaDecoder {
    private class RangeDecoder(bytes: ByteArray, offset: Int, length: Int) {
        private val source = bytes
        private val end = offset + length
        private var position = offset
        private var range = 0
        private var code = 0

        init {
            if (length < 5) throw CompressionException.InvalidData("LZMA chunk is too short")
            if (bytes[position++].toInt() and 0xFF != 0) throw CompressionException.InvalidData("LZMA range coder marker mismatch", position - 1)
            code = ((bytes[position].toInt() and 0xFF) shl 24) or ((bytes[position + 1].toInt() and 0xFF) shl 16) or ((bytes[position + 2].toInt() and 0xFF) shl 8) or (bytes[position + 3].toInt() and 0xFF)
            position += 4
            range = -1
        }

        private fun normalize() {
            if (range and 0xFF000000.toInt() == 0) {
                if (position >= end) throw CompressionException.InvalidData("LZMA input exhausted", position)
                code = (code shl 8) or (source[position++].toInt() and 0xFF)
                range = range shl 8
            }
        }

        fun finish(): Boolean {
            normalize()
            return position == end && code == 0
        }

        fun decodeBit(probs: IntArray, index: Int): Int {
            normalize()
            val prob = probs[index]
            val bound = ((range.toUInt() shr 11) * prob.toUInt()).toInt()

            return if (code.toUInt() < bound.toUInt()) {
                range = bound
                probs[index] = prob + ((0x800 - prob) ushr 5)
                0
            }
            else {
                range -= bound
                code -= bound
                probs[index] = prob - (prob ushr 5)
                1
            }
        }

        fun decodeBitTree(probs: IntArray): Int {
            var symbol = 1
            while (symbol < probs.size) symbol = (symbol shl 1) or decodeBit(probs, symbol)
            return symbol - probs.size
        }

        fun decodeReverseBitTree(probs: IntArray): Int {
            var symbol = 1
            var index = 0
            var result = 0
            while (symbol < probs.size) {
                val bit = decodeBit(probs, symbol)
                symbol = (symbol shl 1) or bit
                result = result or (bit shl index++)
            }
            return result
        }

        fun decodeDirectBits(count: Int): Int {
            var result = 0
            repeat(count) {
                normalize()
                range = range ushr 1
                val t = (code - range) ushr 31
                code -= range and (t - 1)
                result = (result shl 1) or (1 - t)
            }
            return result
        }
    }

    private class LengthCoder {
        val choice = IntArray(2) { PROB_INIT }
        val low = Array(POS_STATE_MAX) { IntArray(LOW_SYMBOLS) { PROB_INIT } }
        val mid = Array(POS_STATE_MAX) { IntArray(MID_SYMBOLS) { PROB_INIT } }
        val high = IntArray(HIGH_SYMBOLS) { PROB_INIT }

        fun reset() {
            choice.fill(PROB_INIT)
            for (values in low) values.fill(PROB_INIT)
            for (values in mid) values.fill(PROB_INIT)
            high.fill(PROB_INIT)
        }

        fun decode(rc: RangeDecoder, posState: Int): Int {
            if (rc.decodeBit(choice, 0) == 0) return rc.decodeBitTree(low[posState]) + MATCH_LEN_MIN
            if (rc.decodeBit(choice, 1) == 0) return rc.decodeBitTree(mid[posState]) + MATCH_LEN_MIN + LOW_SYMBOLS
            return rc.decodeBitTree(high) + MATCH_LEN_MIN + LOW_SYMBOLS + MID_SYMBOLS
        }
    }

    companion {
        private const val PROB_INIT = 1024
        private const val POS_STATE_MAX = 1 shl 4
        private const val MATCH_LEN_MIN = 2
        private const val LOW_SYMBOLS = 1 shl 3
        private const val MID_SYMBOLS = 1 shl 3
        private const val HIGH_SYMBOLS = 1 shl 8
        private const val DIST_STATES = 4
        private const val DIST_SLOTS = 1 shl 6
        private const val DIST_MODEL_START = 4
        private const val DIST_MODEL_END = 14
        private const val ALIGN_BITS = 4

        private val DIST_SPECIAL_SIZES: IntArray = [2, 2, 4, 4, 8, 8, 16, 16, 32, 32]

        private fun distState(length: Int): Int = if (length < DIST_STATES + MATCH_LEN_MIN) length - MATCH_LEN_MIN else DIST_STATES - 1
    }

    private var lc = 3
    private var lp = 0
    private var pb = 2
    private var posMask = 3
    private var literalPosMask = 0

    private var state = 0
    private val reps = IntArray(4)
    private var literalProbs: Array<IntArray> = Array(1 shl 3) { IntArray(0x300) { PROB_INIT } }

    private val isMatch = Array(12) { IntArray(POS_STATE_MAX) { PROB_INIT } }
    private val isRep = IntArray(12) { PROB_INIT }
    private val isRep0 = IntArray(12) { PROB_INIT }
    private val isRep1 = IntArray(12) { PROB_INIT }
    private val isRep2 = IntArray(12) { PROB_INIT }
    private val isRep0Long = Array(12) { IntArray(POS_STATE_MAX) { PROB_INIT } }
    private val distSlots = Array(DIST_STATES) { IntArray(DIST_SLOTS) { PROB_INIT } }
    private val distSpecial = Array(DIST_SPECIAL_SIZES.size) { index -> IntArray(DIST_SPECIAL_SIZES[index]) { PROB_INIT } }
    private val distAlign = IntArray(1 shl ALIGN_BITS) { PROB_INIT }
    private val matchLen = LengthCoder()
    private val repLen = LengthCoder()

    fun configure(lc: Int, lp: Int, pb: Int) {
        this.lc = lc
        this.lp = lp
        this.pb = pb
        posMask = (1 shl pb) - 1
        literalPosMask = (1 shl lp) - 1
        literalProbs = Array(1 shl (lc + lp)) { IntArray(0x300) { PROB_INIT } }
        reset()
    }

    fun reset() {
        state = 0
        reps.fill(0)
        for (values in isMatch) values.fill(PROB_INIT)
        isRep.fill(PROB_INIT)
        isRep0.fill(PROB_INIT)
        isRep1.fill(PROB_INIT)
        isRep2.fill(PROB_INIT)
        for (values in isRep0Long) values.fill(PROB_INIT)
        for (values in distSlots) values.fill(PROB_INIT)
        for (values in distSpecial) values.fill(PROB_INIT)
        distAlign.fill(PROB_INIT)
        for (values in literalProbs) values.fill(PROB_INIT)
        matchLen.reset()
        repLen.reset()
    }

    private fun getByte(output: CompressionOutput, dictStart: Int, distance: Int, dictSize: Long): Int {
        if (distance < 0 || distance.toLong() >= dictSize) return 0
        val offset = output.position - distance - 1
        if (offset < dictStart) return 0
        return output.bytes[offset].toInt() and 0xFF
    }

    private fun updateLiteralState() {
        state = if (state <= 3) 0 else if (state <= 9) state - 3 else state - 6
    }

    private fun updateMatchState() {
        state = if (state < 7) 7 else 10
    }

    private fun updateLongRepState() {
        state = if (state < 7) 8 else 11
    }

    private fun updateShortRepState() {
        state = if (state < 7) 9 else 11
    }

    private fun decodeLiteral(rc: RangeDecoder, output: CompressionOutput, dictStart: Int, dictSize: Long) {
        val position = output.position - dictStart
        val previousByte = getByte(output, dictStart, 0, dictSize)
        val subcoderIndex = (previousByte ushr (8 - lc)) + ((position and literalPosMask) shl lc)
        val probs = literalProbs[subcoderIndex]
        var symbol = 1

        if (state < 7) {
            while (symbol < 0x100) symbol = (symbol shl 1) or rc.decodeBit(probs, symbol)
        }
        else {
            var matchByte = getByte(output, dictStart, reps[0], dictSize)
            var offset = 0x100
            while (symbol < 0x100) {
                matchByte = matchByte shl 1
                val matchBit = matchByte and offset
                val bit = rc.decodeBit(probs, offset + matchBit + symbol)
                symbol = (symbol shl 1) or bit
                offset = offset and ((0 - bit) xor matchBit.inv())
            }
        }

        output.writeByte(symbol)
        updateLiteralState()
    }

    private fun decodeMatch(rc: RangeDecoder, posState: Int): Int {
        updateMatchState()
        reps[3] = reps[2]
        reps[2] = reps[1]
        reps[1] = reps[0]
        val length = matchLen.decode(rc, posState)
        val distSlot = rc.decodeBitTree(distSlots[distState(length)])

        reps[0] = if (distSlot < DIST_MODEL_START) distSlot
        else {
            val limit = (distSlot ushr 1) - 1
            var distance = (2 or (distSlot and 1)) shl limit
            if (distSlot < DIST_MODEL_END) {
                distance = distance or rc.decodeReverseBitTree(distSpecial[distSlot - DIST_MODEL_START])
            }
            else {
                distance = distance or (rc.decodeDirectBits(limit - ALIGN_BITS) shl ALIGN_BITS)
                distance = distance or rc.decodeReverseBitTree(distAlign)
            }
            distance
        }

        return length
    }

    private fun decodeRepMatch(rc: RangeDecoder, posState: Int): Int {
        if (rc.decodeBit(isRep0, state) == 0) {
            if (rc.decodeBit(isRep0Long[state], posState) == 0) {
                updateShortRepState()
                return 1
            }
        }
        else {
            val temp: Int
            if (rc.decodeBit(isRep1, state) == 0) temp = reps[1]
            else {
                if (rc.decodeBit(isRep2, state) == 0) temp = reps[2]
                else {
                    temp = reps[3]
                    reps[3] = reps[2]
                }
                reps[2] = reps[1]
            }
            reps[1] = reps[0]
            reps[0] = temp
        }

        updateLongRepState()
        return repLen.decode(rc, posState)
    }

    fun decode(
        compressed: ByteArray,
        compressedOffset: Int,
        compressedLength: Int,
        uncompressedSize: Int,
        output: CompressionOutput,
        dictStart: Int,
        dictSize: Long,
    ): Boolean {
        val rc = RangeDecoder(compressed, compressedOffset, compressedLength)
        val chunkEnd = output.position + uncompressedSize

        while (output.position < chunkEnd) {
            val posState = (output.position - dictStart) and posMask
            if (rc.decodeBit(isMatch[state], posState) == 0) decodeLiteral(rc, output, dictStart, dictSize)
            else {
                val length = if (rc.decodeBit(isRep, state) == 0) decodeMatch(rc, posState) else decodeRepMatch(rc, posState)
                val distance = reps[0]
                if (distance < 0 || distance.toLong() >= dictSize) throw CompressionException.InvalidData("Invalid LZMA match distance")
                val produced = output.position - dictStart
                if (distance >= produced) throw CompressionException.InvalidData("Invalid LZMA match distance")
                if (length > chunkEnd - output.position) throw CompressionException.InvalidData("LZMA match exceeds chunk size")
                output.copyMatch(distance + 1, length, dictStart - output.start)
            }
        }

        return rc.finish()
    }
}
